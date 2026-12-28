use axum::{extract::State, routing::get, Json, Router};
use serde::{Deserialize, Serialize};
use std::sync::Arc;
use url::Url;

const MIN_SECONDS: u32 = 1;

#[derive(Clone, Debug, Deserialize, Serialize)]
struct Video {
    id: String,
    title: String,
    duration_seconds: u32,
    stream_url: String,
    content_class: String,
    #[serde(default)]
    dance_style: String,
}
fn approved(v: &Video) -> bool {
    v.duration_seconds >= MIN_SECONDS && v.duration_seconds <= 864_000
        && matches!(v.content_class.as_str(), "nonsexual_dance" | "nonsexual_video")
        && !v.id.trim().is_empty()
        && !v.title.trim().is_empty()
        && Url::parse(&v.stream_url).is_ok_and(|url| url.scheme() == "https"
            && url.has_host() && url.username().is_empty() && url.password().is_none())
}
/// Adapters for licensed, curated dance catalogs implement this contract.
/// Each new source must independently enforce rights and content review.
trait DanceCatalog {
    fn videos(&self) -> Vec<Video>;
}
struct ManifestCatalog(Vec<Video>);
impl DanceCatalog for ManifestCatalog {
    fn videos(&self) -> Vec<Video> { self.0.clone() }
}
#[derive(Serialize)]
struct Response { videos: Vec<Video>, minimum_duration_seconds: u32 }

async fn videos(State(catalog): State<Arc<Vec<Video>>>) -> Json<Response> {
    Json(Response { videos: catalog.iter().filter(|v| approved(v)).cloned().collect(), minimum_duration_seconds: MIN_SECONDS })
}
#[tokio::main]
async fn main() {
    let path = std::env::var("DANSLAB_CATALOG").unwrap_or("catalog.json".into());
    let data = std::fs::read_to_string(path).expect("Supply a reviewed catalog.json");
    let source = ManifestCatalog(serde_json::from_str(&data).expect("Invalid catalog JSON"));
    let entries = source.videos().into_iter().filter(approved).collect::<Vec<_>>();
    eprintln!("Loaded {} reviewed nonsexual clips with a known duration. Serve behind an HTTPS reverse proxy.", entries.len());
    let app = Router::new().route("/v1/videos", get(videos)).with_state(Arc::new(entries));
    let addr = std::env::var("DANSLAB_BIND").unwrap_or("127.0.0.1:8080".into());
    let tcp = tokio::net::TcpListener::bind(addr).await.expect("Bind failed");
    axum::serve(tcp, app).await.expect("Server failed");
}
#[cfg(test)]
mod tests {
    use super::*;
    fn video() -> Video { Video { id: "1".into(), title: "Dance class".into(), duration_seconds: 900,
        stream_url: "https://example.org/class.mp4".into(), content_class: "nonsexual_dance".into(), dance_style: "Jazz".into() } }
    #[test] fn rejects_unknown_duration_and_unreviewed() {
        let mut v = video(); assert!(approved(&v)); v.duration_seconds = 899; assert!(approved(&v)); v.duration_seconds = 0; assert!(!approved(&v));
        v.duration_seconds = 900; v.content_class = "nonsexual_video".into(); assert!(approved(&v));
        v.content_class = "unknown".into(); assert!(!approved(&v));
    }
    #[test] fn https_required() { let mut v = video(); v.stream_url = "file:///data/test".into(); assert!(!approved(&v)); }
}
