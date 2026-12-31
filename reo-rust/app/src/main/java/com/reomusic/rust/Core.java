package com.reomusic.rust;

import org.json.JSONException;
import org.json.JSONObject;

final class Core {
    static { System.loadLibrary("reo"); }
    private static native String call(String op, String arg);

    static JSONObject event(String op, String arg) {
        try { return new JSONObject(call(op, arg)); }
        catch (JSONException e) { throw new IllegalStateException("Invalid Rust response", e); }
    }
}
