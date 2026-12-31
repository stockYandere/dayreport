package com.dongwon.sleeptimeline;

import android.content.*;
import android.content.pm.*;
import android.provider.Settings;
import android.telecom.TelecomManager;
import java.util.*;

final class BlockStore {
    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("blocked_apps", Context.MODE_PRIVATE);
    }

    static Set<String> protectedApps(Context c) {
        HashSet<String> names = new HashSet<>();
        names.add(c.getPackageName());
        PackageManager pm = c.getPackageManager();
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        for (ResolveInfo ri : pm.queryIntentActivities(home, PackageManager.MATCH_DEFAULT_ONLY))
            if (ri.activityInfo != null) names.add(ri.activityInfo.packageName);
        for (Intent i : new Intent[]{home, new Intent(Settings.ACTION_SETTINGS), new Intent(Intent.ACTION_DIAL)}) {
            ResolveInfo ri = pm.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY);
            if (ri != null && ri.activityInfo != null) names.add(ri.activityInfo.packageName);
        }
        TelecomManager telecom = (TelecomManager)c.getSystemService(Context.TELECOM_SERVICE);
        if (telecom != null) names.add(telecom.getDefaultDialerPackage());
        String ime = Settings.Secure.getString(c.getContentResolver(),Settings.Secure.DEFAULT_INPUT_METHOD);
        if (ime != null) names.add(ime.split("/")[0]);
        return names;
    }

    static BlockCatalog load(Context c) {
        Map<String,?> entries = new HashMap<>(prefs(c).getAll());
        entries.keySet().removeAll(protectedApps(c));
        return new BlockCatalog(entries);
    }
}
