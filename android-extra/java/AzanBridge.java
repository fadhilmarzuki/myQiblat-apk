package com.fadhilmarzuki.myqiblat;

import android.app.NotificationManager;
import android.content.Context;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

import org.json.JSONArray;
import org.json.JSONObject;

@CapacitorPlugin(name = "MyqAzan")
public class AzanBridge extends Plugin {
    JSObject status() {
        Context c = getContext();
        JSObject r = new JSObject();
        r.put("count", AzanScheduler.load(c).length());
        r.put("next", AzanScheduler.nextAt(c));
        r.put("exact", AzanScheduler.canExact(c));
        return r;
    }

    @PluginMethod
    public void setSchedule(PluginCall call) {
        try {
            AzanScheduler.ensureChannels(getContext());
            AzanScheduler.replace(getContext(), new JSONArray(call.getString("items", "[]")));
            call.resolve(status());
        } catch (Exception e) {
            call.reject("setSchedule: " + e.getMessage());
        }
    }

    @PluginMethod
    public void test(PluginCall call) {
        try {
            AzanScheduler.ensureChannels(getContext());
            AzanScheduler.add(getContext(), new JSONObject(call.getString("item", "{}")));
            call.resolve(status());
        } catch (Exception e) {
            call.reject("test: " + e.getMessage());
        }
    }

    @PluginMethod
    public void getStatus(PluginCall call) {
        call.resolve(status());
    }

    @PluginMethod
    public void stop(PluginCall call) {
        NotificationManager nm = (NotificationManager) getContext().getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.cancelAll();
        call.resolve();
    }
}
