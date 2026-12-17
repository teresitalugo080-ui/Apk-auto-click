package com.autoclick2x;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(48, 96, 48, 48);

        TextView info = new TextView(this);
        info.setTextSize(18);
        info.setText("AutoClick 2X\n\nSigue los pasos en orden.\n\n"
                + "Si Android dice \"Ajuste restringido\" en el paso 1: abre Información de la app, "
                + "menú ⋮ y toca \"Permitir ajustes restringidos\".\n");
        root.addView(info);

        add(root, "Información de la app (ajustes restringidos)", () -> startActivity(new Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))));
        add(root, "1. Activar accesibilidad (mostrar sobre apps y tocar)", () -> startActivity(
                new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        add(root, "2. Segundo plano (batería sin restricciones)", () -> startActivity(
                new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)));
        add(root, "3. Abrir panel flotante", () -> {
            if (BotService.instance == null) {
                toast("Falta el paso 1");
            } else {
                BotService.instance.showPanel();
                moveTaskToBack(true);
            }
        });

        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        setContentView(scroll);
    }

    private void add(LinearLayout root, String text, Runnable action) {
        Button b = new Button(this);
        b.setText(text);
        b.setOnClickListener(v -> action.run());
        root.addView(b);
    }

    private void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_LONG).show();
    }
}
