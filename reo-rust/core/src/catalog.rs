//! Anonymous YouTube Music catalogue. Only metadata endpoints are allowed.
//! Media stays in the visible YouTube player.
use serde::{Deserialize, Serialize};
use serde_json::{json, Value};
use std::collections::HashSet;

#[derive(Default, Clone, Serialize, Deserialize, Debug)]
#[serde(default)]
pub struct Item {
    pub kind: String,
    pub id: String,
    pub title: String,
    pub sub: String,
    pub img: String,
    pub params: String,
    pub artist: String,
    pub artist_id: String,
}

#[derive(Default, Serialize, Deserialize)]
pub struct Shelf {
    pub title: String,
    pub items: Vec<Item>,
}

#[derive(Default, Serialize, Deserialize)]
pub struct Page {
    pub chips: Vec<Item>,
    pub shelves: Vec<Shelf>,
    pub hero: Option<Item>,
    pub more: String,
}
fn string(v: &Value) -> String {
    v.as_str().unwrap_or_default().to_owned()
}
fn text(v: &Value) -> String {
    if let Some(s) = v["simpleText"].as_str() {
        return s.trim().to_owned();
    }
    v["runs"]
        .as_array()
        .into_iter()
        .flatten()
        .filter_map(|r| r["text"].as_str())
        .collect::<String>()
        .trim()
        .to_owned()
}
fn first(v: &Value, paths: &[&str]) -> String {
    paths
        .iter()
        .filter_map(|p| v.pointer(p)?.as_str())
        .find(|x| !x.is_empty())
        .unwrap_or_default()
        .to_owned()
}
pub fn valid(id: &str) -> bool {
    !id.is_empty()
        && id.len() <= 180
        && id
            .bytes()
            .all(|c| c.is_ascii_alphanumeric() || c == b'-' || c == b'_')
}
pub fn video(id: &str) -> bool {
    id.len() == 11 && valid(id)
}
fn image(v: &Value) -> String {
    for key in [
        "/thumbnail/musicThumbnailRenderer/thumbnail/thumbnails",
        "/thumbnailRenderer/musicThumbnailRenderer/thumbnail/thumbnails",
        "/thumbnail/thumbnails",
        "/foregroundThumbnail/musicThumbnailRenderer/thumbnail/thumbnails",
    ] {
        if let Some(list) = v.pointer(key).and_then(Value::as_array) {
            let best = list
                .iter()
                .filter(|x| {
                    x["url"].as_str().is_some_and(|u| {
                        [
                            "https://i.ytimg.com/",
                            "https://yt3.ggpht.com/",
                            "https://yt3.googleusercontent.com/",
                            "https://lh3.googleusercontent.com/",
                            "https://music.youtube.com/image/",
                            "https://i9.ytimg.com/",
                        ]
                        .iter()
                        .any(|p| u.starts_with(p))
                    })
                })
                .min_by_key(|x| x["width"].as_u64().unwrap_or(0).abs_diff(400));
            if let Some(x) = best {
                return string(&x["url"]);
            }
        }
    }
    String::new()
}
fn label(v: &Value) -> &Value {
    v.pointer("/flexColumns/0/musicResponsiveListItemFlexColumnRenderer/text")
        .unwrap_or(&v["title"])
}
fn parse_item(v: &Value) -> Option<Item> {
    let main = label(v);
    let mut t = Item {
        title: text(main),
        img: image(v),
        ..Item::default()
    };
    if t.title.is_empty() {
        t.title = text(&v["buttonText"])
    }
    if t.title.is_empty() {
        return None;
    }
    let secondary = v
        .pointer("/flexColumns/1/musicResponsiveListItemFlexColumnRenderer/text")
        .or_else(|| v.get("shortBylineText"))
        .unwrap_or(&v["subtitle"]);
    t.sub = text(secondary);
    for run in secondary["runs"].as_array().into_iter().flatten() {
        if let Some(id) = run
            .pointer("/navigationEndpoint/browseEndpoint/browseId")
            .and_then(Value::as_str)
            .filter(|id| id.starts_with("UC") && valid(id))
        {
            t.artist_id = id.to_owned();
            t.artist = string(&run["text"]);
            break;
        }
    }
    let endpoints = [
        &v["navigationEndpoint"],
        &main["runs"][0]["navigationEndpoint"],
        &v["clickCommand"],
        &v["onTap"],
    ];
    let mut vid = first(v, &["/playlistItemData/videoId", "/videoId"]);
    for ep in endpoints {
        let b = &ep["browseEndpoint"];
        if let Some(id) = b["browseId"].as_str().filter(|s| valid(s)) {
            let page_type =
                "/browseEndpointContextSupportedConfigs/browseEndpointContextMusicConfig/pageType";
            let kind = first(b, &[page_type]);
            t.kind = if id.starts_with("UC") || kind.ends_with("ARTIST") {
                "artist"
            } else if id.starts_with("MPRE") || kind.ends_with("ALBUM") {
                "album"
            } else if id.starts_with("VL") || kind.ends_with("PLAYLIST") {
                "playlist"
            } else {
                "browse"
            }
            .into();
            t.id = id.to_owned();
            t.params = string(&b["params"]);
            return Some(t);
        }
        let watch = &ep["watchEndpoint"];
        if vid.is_empty() {
            vid = string(&watch["videoId"])
        }
        if video(&vid) {
            break;
        }
        let list = first(
            ep,
            &[
                "/watchPlaylistEndpoint/playlistId",
                "/watchEndpoint/playlistId",
            ],
        );
        if valid(&list) {
            t.kind = "playlist".into();
            t.id = format!("VL{list}");
            return Some(t);
        }
    }
    if !video(&vid) {
        return None;
    }
    t.id = vid;
    t.kind = "song".into();
    if t.img.is_empty() {
        t.img = format!("https://i.ytimg.com/vi/{}/hqdefault.jpg", t.id)
    }
    Some(t)
}
fn gather(v: &Value, items: &mut Vec<Item>) {
    if items.len() >= 250 {
        return;
    }
    if let Some(a) = v.as_array() {
        for x in a {
            gather(x, items)
        }
        return;
    }
    for r in [
        "musicTwoRowItemRenderer",
        "musicResponsiveListItemRenderer",
        "musicMultiRowListItemRenderer",
        "musicCardShelfRenderer",
        "playlistPanelVideoRenderer",
        "musicNavigationButtonRenderer",
    ] {
        if let Some(w) = v.get(r) {
            if let Some(item) = parse_item(w) {
                items.push(item)
            }
            if r == "musicCardShelfRenderer" {
                gather(&w["contents"], items)
            }
            return;
        }
    }
    for key in [
        "itemSectionRenderer",
        "contents",
        "items",
        "playlistPanelVideoWrapperRenderer",
        "primaryRenderer",
        "musicShelfRenderer",
        "musicPlaylistShelfRenderer",
        "continuationItems",
    ] {
        if let Some(w) = v.get(key) {
            gather(w, items)
        }
    }
}
fn shelf_title(v: &Value) -> String {
    for p in [
        "/title",
        "/header/musicCarouselShelfBasicHeaderRenderer/title",
        "/header/gridHeaderRenderer/title",
        "/header/musicShelfHeaderRenderer/title",
    ] {
        if let Some(z) = v.pointer(p) {
            let s = text(z);
            if !s.is_empty() {
                return s;
            }
        }
    }
    String::new()
}
impl Page {
    fn push(&mut self, title: String, items: Vec<Item>) {
        if items.is_empty() {
            return;
        }
        if let Some(shelf) = self
            .shelves
            .last_mut()
            .filter(|s| title.is_empty() && s.title.is_empty())
        {
            shelf.items.extend(items);
        } else {
            self.shelves.push(Shelf { title, items })
        }
    }
    fn walk(&mut self, value: &Value) {
        if let Some(a) = value.as_array() {
            for x in a {
                self.walk(x)
            }
            return;
        }
        let Some(map) = value.as_object() else { return };
        for (k, v) in map {
            match k.as_str() {
                "musicCarouselShelfRenderer"
                | "musicShelfRenderer"
                | "musicPlaylistShelfRenderer"
                | "gridRenderer"
                | "playlistPanelRenderer"
                | "musicShelfContinuation"
                | "musicPlaylistShelfContinuation"
                | "appendContinuationItemsAction" => {
                    let mut items = vec![];
                    for key in ["contents", "items", "continuationItems"] {
                        gather(&v[key], &mut items)
                    }
                    self.push(shelf_title(v), items);
                    self.continuation(v);
                }
                "musicCardShelfRenderer"
                | "musicResponsiveListItemRenderer"
                | "musicTwoRowItemRenderer"
                | "musicMultiRowListItemRenderer" => {
                    let mut items = vec![];
                    gather(value, &mut items);
                    self.push(String::new(), items);
                }
                "musicImmersiveHeaderRenderer"
                | "musicVisualHeaderRenderer"
                | "musicResponsiveHeaderRenderer"
                | "musicDetailHeaderRenderer" => {
                    self.hero = Some(Item {
                        title: text(&v["title"]),
                        sub: text(&v["subtitle"]),
                        artist: text(&v["straplineTextOne"]),
                        artist_id: first(v,&["/straplineTextOne/runs/0/navigationEndpoint/browseEndpoint/browseId"]),
                        img: image(v),
                        ..Item::default()
                    });
                }
                "chipCloudChipRenderer" => {
                    let ep = &v["navigationEndpoint"];
                    let mut c = Item {
                        title: text(&v["text"]),
                        ..Item::default()
                    };
                    if let Some(query) = ep["searchEndpoint"]["query"].as_str() {
                        c.kind = "search".into();
                        c.id = query.to_owned();
                        c.params = string(&ep["searchEndpoint"]["params"]);
                    } else {
                        c.kind = "browse".into();
                        c.id = string(&ep["browseEndpoint"]["browseId"]);
                        c.params = string(&ep["browseEndpoint"]["params"]);
                    }
                    if !c.title.is_empty() && !c.id.is_empty() && !c.params.is_empty() {
                        self.chips.push(c)
                    }
                }
                "menu"
                | "buttons"
                | "trackingParams"
                | "overlay"
                | "thumbnail"
                | "navigationEndpoint"
                | "responseContext"
                | "frameworkUpdates"
                | "background"
                | "playabilityStatus"
                | "feedbackEndpoint"
                | "chipCloudChipContinuation" => {}
                _ => self.walk(v),
            }
        }
    }
    fn continuation(&mut self, v: &Value) {
        let mut token = first(v, &["/continuations/0/nextContinuationData/continuation"]);
        for k in ["contents", "continuationItems"] {
            if let Some(last) = v[k].as_array().and_then(|a| a.last()) {
                if let Some(s) = last
                    .pointer(
                        "/continuationItemRenderer/continuationEndpoint/continuationCommand/token",
                    )
                    .and_then(Value::as_str)
                {
                    token = s.to_owned()
                }
            }
        }
        if !token.is_empty() {
            self.more = token
        }
    }
}
pub fn parse(raw: &str) -> Result<Page, &'static str> {
    let crate::metadata::Metadata(doc) = serde_json::from_str(raw).map_err(|_| "format")?;
    if doc.get("error").is_some() {
        return Err("source");
    }
    let mut page = Page::default();
    for field in [
        "header",
        "contents",
        "continuationContents",
        "onResponseReceivedActions",
        "onResponseReceivedEndpoints",
    ] {
        page.walk(&doc[field])
    }
    let mut seen = HashSet::new();
    for shelf in &mut page.shelves {
        if let Some(header) = &page.hero {
            for track in shelf
                .items
                .iter_mut()
                .filter(|i| i.kind == "song" && i.sub.is_empty())
            {
                track.sub.clone_from(&header.artist);
                track.artist.clone_from(&header.artist);
                track.artist_id.clone_from(&header.artist_id);
            }
        }
        shelf
            .items
            .retain(|i| seen.insert((i.id.clone(), i.params.clone())));
    }
    page.shelves.retain(|s| !s.items.is_empty());
    if page.shelves.is_empty() && doc.get("contents").is_none() {
        return Err("empty");
    }
    Ok(page)
}
pub fn plan(arg: &Value) -> Option<Value> {
    let r = &arg["route"];
    let kind = r["kind"].as_str()?;
    let id = r["id"].as_str().unwrap_or_default().trim();
    let date = arg["date"].as_str()?;
    if date.len() != 8 || !date.bytes().all(|c| c.is_ascii_digit()) {
        return None;
    }
    let mut client = json!({"clientName":"WEB_REMIX","clientVersion":format!("1.{date}.01.00")});
    for k in ["hl", "gl"] {
        if let Some(s) = arg[k].as_str().filter(|s| !s.is_empty() && s.len() <= 8) {
            client[k] = json!(s)
        }
    }
    let mut body = json!({"context":{"client":client}});
    let path = match kind {
        "search" if !id.is_empty() && id.len() <= 1024 => {
            body["query"] = json!(id);
            "search"
        }
        "radio" if video(id) => {
            body["videoId"] = json!(id);
            body["playlistId"] = json!(format!("RDAMVM{id}"));
            "next"
        }
        "home" | "explore" | "charts" | "moods" | "album" | "playlist" | "artist" | "browse" => {
            let browse = match kind {
                "home" => "FEmusic_home",
                "explore" => "FEmusic_explore",
                "charts" => "FEmusic_charts",
                "moods" => "FEmusic_moods_and_genres",
                _ if valid(id) => id,
                _ => return None,
            };
            body["browseId"] = json!(browse);
            "browse"
        }
        _ => return None,
    };
    if let Some(params) = r["params"]
        .as_str()
        .filter(|s| !s.is_empty() && s.len() < 4096)
    {
        body["params"] = json!(params)
    }
    if let Some(token) = r["more"]
        .as_str()
        .filter(|s| !s.is_empty() && s.len() < 8192)
    {
        body = json!({"context":{"client":body["context"]["client"]},"continuation":token});
    }
    Some(json!({"endpoint":path,"body":body}))
}
#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn mixed_search_and_radio_metadata() {
        let data = r#"{"contents":{"sectionListRenderer":{"contents":[{"itemSectionRenderer":{"contents":[{"musicResponsiveListItemRenderer":{"playlistItemData":{"videoId":"01234567890"},"flexColumns":[{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"नमस्ते"}]}}}]}}]}},{"musicTwoRowItemRenderer":{"title":{"runs":[{"text":"Artist"}]},"navigationEndpoint":{"browseEndpoint":{"browseId":"UCabc"}}}},{"playlistPanelRenderer":{"contents":[{"playlistPanelVideoRenderer":{"videoId":"12345678901","title":{"runs":[{"text":"Up next"}]}}}]}}]}}}"#;
        let page = parse(data).unwrap();
        let rows = &page.shelves[0].items;
        assert_eq!(rows[0].title, "नमस्ते");
        assert_eq!(rows[1].kind, "artist");
        assert_eq!(rows[2].title, "Up next");
        assert!(parse(r#"{"error":{"code":403}}"#).is_err());
    }
}
