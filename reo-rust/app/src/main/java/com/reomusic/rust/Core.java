package com.reomusic.rust;

import org.json.JSONException;
import org.json.JSONObject;

final class Core {
  static {
    System.loadLibrary("reo");
  }

  static native String call(String op, String arg);

  static JSONObject event(String op, String arg) {
    try {
      String value = call(op, arg);
      return "null".equals(value) ? new JSONObject() : new JSONObject(value);
    } catch (JSONException e) {
      throw new IllegalStateException("Invalid Rust response", e);
    }
  }
}
