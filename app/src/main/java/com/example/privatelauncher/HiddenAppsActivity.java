package com.example.privatelauncher;

import android.app.Activity;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public class HiddenAppsActivity extends Activity {
    static final String EXTRA_UNLOCKED = "unlocked";

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (!getIntent().getBooleanExtra(EXTRA_UNLOCKED, false)) {
            finish();
            return;
        }

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(16, 20, 16, 16);
        TextView title = new TextView(this);
        title.setText("Private apps");
        title.setTextSize(22);
        page.addView(title);
        TextView hint = new TextView(this);
        hint.setText("Select apps to hide from this launcher's home list.");
        page.addView(hint);

        ScrollView scroll = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        for (ResolveInfo app : MainActivity.launcherApps(this)) {
            String packageName = app.activityInfo.packageName;
            CheckBox item = new CheckBox(this);
            item.setText(app.loadLabel(getPackageManager()));
            item.setChecked(MainActivity.getHiddenApps(this).contains(packageName));
            item.setOnCheckedChangeListener((button, checked) ->
                    MainActivity.setHidden(this, packageName, checked));
            list.addView(item);
        }
        scroll.addView(list);
        page.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        MainActivity.applySystemBarInsets(page);
        setContentView(page);
    }
}
