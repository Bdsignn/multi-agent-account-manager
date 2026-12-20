// Multi Muse • Optional, process-local browser location for account pages.
// No OS setting, permissions, proxy or remote login data is modified.
use serde::{Deserialize, Serialize};
use tauri::{AppHandle, Webview};

#[derive(Clone, Debug, Serialize, Deserialize, PartialEq)]
#[serde(rename_all = "camelCase", deny_unknown_fields)]
pub(crate) struct Location {
  country: String,
  #[serde(default)]
  address: String,
  latitude: f64,
  longitude: f64,
}

fn manager_only(view: &Webview) -> Result<(), String> {
  if view.label() != "manager" {
    return Err("Manager only".into());
  }
  Ok(())
}

#[cfg(any(windows, target_os = "android"))]
static ACTIVE: tokio::sync::Mutex<Option<Location>> = tokio::sync::Mutex::const_new(None);

#[cfg(windows)]
async fn apply(view: &Webview, point: Option<&Location>) -> Result<(), String> {
  let (method, params) = match point {
    Some(p) => ("Emulation.setGeolocationOverride", serde_json::json!({
      "latitude": p.latitude, "longitude": p.longitude, "accuracy": 100.0
    }).to_string()),
    None => ("Emulation.clearGeolocationOverride", "{}".to_owned()),
  };
  crate::platform::windows_emulation(view, method, params).await
}

// Serialize view creation with changes made while another tab is still opening.
#[cfg(windows)]
pub(crate) async fn on_open(view: &Webview) -> Result<(), String> {
  let state = ACTIVE.lock().await;
  if state.is_some() { apply(view, state.as_ref()).await?; }
  Ok(())
}

#[tauri::command]
pub(crate) async fn browser_location(app: AppHandle, webview: Webview) -> Result<Option<Location>, String> {
  manager_only(&webview)?;
  #[cfg(target_os = "android")]
  {
    let value = crate::platform::mobile::get_browser_point(&app).await?;
    if value.get("country").is_none() { return Ok(None); }
    serde_json::from_value(value).map(Some).map_err(|e| e.to_string())
  }
  #[cfg(windows)]
  { let _ = app; Ok(ACTIVE.lock().await.clone()) }
  #[cfg(not(any(windows, target_os = "android")))]
  { Ok(None) }
}

#[tauri::command]
pub(crate) async fn set_browser_location(
  app: AppHandle, webview: Webview, location: Option<Location>
) -> Result<usize, String> {
  manager_only(&webview)?;
  #[cfg(not(any(windows, target_os = "android")))]
  { let _ = (app, location); Err("Browser location is available on Android and Windows.".into()) }
  #[cfg(any(windows, target_os = "android"))]
  {
    #[cfg(windows)]
    use tauri::Manager;
    if let Some(p) = &location {
      if p.address.chars().count() > 300 || p.country.len() != 2 || !p.country.bytes().all(|c| c.is_ascii_uppercase())
        || !(-90.0..=90.0).contains(&p.latitude) || !(-180.0..=180.0).contains(&p.longitude) {
        return Err("Invalid location".into());
      }
    }
    let mut current = ACTIVE.lock().await;
    #[cfg(target_os = "android")]
    {
      let point = location.as_ref().map(|p| (p.country.as_str(), p.address.as_str(), p.latitude, p.longitude));
      let count = crate::platform::mobile::set_browser_point(&app, point).await?;
      *current = location;
      Ok(count)
    }
    #[cfg(windows)]
    {
    let mut changed: Vec<Webview> = Vec::new();
    for (label, view) in app.webviews() {
      if !label.strip_prefix("account-").is_some_and(|num| num.parse::<u64>().is_ok()) { continue; }
      if let Err(err) = apply(&view, location.as_ref()).await {
        if app.get_webview(&label).is_none() { continue; }
        changed.push(view);
        let mut rollback_ok = true;
        for old in &changed {
          if apply(old, current.as_ref()).await.is_err() { rollback_ok = false; }
        }
        return Err(if rollback_ok {err} else {format!("{err}. Restart Multi Muse to reset all locations.")});
      }
      changed.push(view);
    }
    *current = location;
    Ok(changed.len())
    }
  }
}

#[tauri::command]
pub(crate) async fn search_browser_location(app: AppHandle, webview: Webview, query: String) -> Result<Vec<Location>, String> {
  manager_only(&webview)?;
  let query = query.trim();
  if !(3..=200).contains(&query.chars().count()) { return Err("Enter an address (3–200 characters).".into()); }
  #[cfg(target_os = "android")]
  {
    let value = crate::platform::mobile::search_browser_location(&app, query).await?;
    let results = value.get("results").cloned().unwrap_or_else(|| serde_json::json!([]));
    let points: Vec<Location> = serde_json::from_value(results).map_err(|e| e.to_string())?;
    Ok(points.into_iter().filter(|p| p.country.len()==2 && p.country.bytes().all(|c| c.is_ascii_uppercase()) &&
      (-90.0..=90.0).contains(&p.latitude) && (-180.0..=180.0).contains(&p.longitude) && p.address.chars().count()<=300).take(5).collect())
  }
  #[cfg(not(target_os = "android"))]
  { let _ = app; Err("Address search is available on Android; enter coordinates manually.".into()) }
}
