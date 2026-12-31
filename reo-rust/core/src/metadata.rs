//! Trim irrelevant menu trees and tracking fields during deserialization.
//! In particular, a single song may carry dozens of unrelated menu actions.
use serde::de::{Deserialize, Deserializer, IgnoredAny, MapAccess, SeqAccess, Visitor};
use serde_json::{Map, Value};
use std::fmt;

pub struct Metadata(pub Value);

impl<'de> Deserialize<'de> for Metadata {
    fn deserialize<D: Deserializer<'de>>(input: D) -> Result<Self, D::Error> {
        input.deserialize_any(Node).map(Metadata)
    }
}

struct Node;

impl<'de> Visitor<'de> for Node {
    type Value = Value;
    fn expecting(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        f.write_str("a catalogue response")
    }
    fn visit_map<A: MapAccess<'de>>(self, mut input: A) -> Result<Value, A::Error> {
        let mut out = Map::new();
        while let Some(key) = input.next_key::<String>()? {
            match key.as_str() {
                "menu"
                | "buttons"
                | "trackingParams"
                | "clickTrackingParams"
                | "thumbnailOverlay"
                | "overlay"
                | "accessibility"
                | "accessibilityData"
                | "loggingContext"
                | "responseContext"
                | "playabilityStatus"
                | "badges"
                | "frameworkUpdates"
                | "background"
                | "playerOverlays"
                | "microformat"
                | "feedbackEndpoint"
                | "playNavigationEndpoint"
                | "videoReporting" => {
                    input.next_value::<IgnoredAny>()?;
                }
                _ => {
                    out.insert(key, input.next_value::<Metadata>()?.0);
                }
            }
        }
        Ok(Value::Object(out))
    }
    fn visit_seq<A: SeqAccess<'de>>(self, mut input: A) -> Result<Value, A::Error> {
        let mut out = Vec::new();
        while let Some(value) = input.next_element::<Metadata>()? {
            out.push(value.0);
        }
        Ok(Value::Array(out))
    }
    fn visit_str<E>(self, s: &str) -> Result<Value, E> {
        Ok(s.into())
    }
    fn visit_string<E>(self, s: String) -> Result<Value, E> {
        Ok(s.into())
    }
    fn visit_u64<E>(self, n: u64) -> Result<Value, E> {
        Ok(n.into())
    }
    fn visit_i64<E>(self, n: i64) -> Result<Value, E> {
        Ok(n.into())
    }
    fn visit_f64<E>(self, n: f64) -> Result<Value, E> {
        Ok(n.into())
    }
    fn visit_bool<E>(self, b: bool) -> Result<Value, E> {
        Ok(b.into())
    }
    fn visit_unit<E>(self) -> Result<Value, E> {
        Ok(Value::Null)
    }
}
