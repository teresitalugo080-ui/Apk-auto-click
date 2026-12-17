package com.autoclick2x;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {

    private TextView state;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 20);
        root.setPadding(pad, pad * 2, pad, pad);

        root.addView(Ui.text(this, "AutoClick 2X", 28, Color.WHITE));
        root.addView(Ui.text(this, "Versión 2.0 · funciona sin Internet", 14, Ui.MUTED));

        LinearLayout setup = card(root, "Estado");
        state = Ui.text(this, "", 16, Color.WHITE);
        setup.addView(state);
        Ui.button(this, setup, "Activar servicio", Ui.ACCENT, v -> askConsent());
        Ui.button(this, setup, "Abrir panel flotante", Ui.ACCENT, v -> openPanel());
        Ui.button(this, setup, "Apagar servicio por completo", Ui.DANGER, v -> turnOff());

        LinearLayout privacy = card(root, "Privacidad");
        privacy.addView(Ui.text(this,
                "• Captura la pantalla solo mientras el bot está activo.\n"
                + "• Analiza la zona que elijas y descarta la imagen.\n"
                + "• No lee texto ni contraseñas y no guarda archivos.\n"
                + "• No tiene permiso de Internet.\n"
                + "• Se detiene al apagar la pantalla.", 14, Ui.MUTED));

        LinearLayout help = card(root, "Ayuda");
        help.addView(Ui.text(this, "Si Android muestra \"Ajuste restringido\": abre la "
                + "información de la app, menú ⋮, \"Permitir ajustes restringidos\".\n\n"
                + "Apps de banco pueden negarse a abrir con un servicio de accesibilidad activo. "
                + "Apágalo al terminar.", 14, Ui.MUTED));
        Ui.button(this, help, "Información de la app", Ui.NEUTRAL, v -> startActivity(new Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))));
        Ui.button(this, help, "Ajustes de batería (opcional)", Ui.NEUTRAL, v -> startActivity(
                new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)));

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Ui.BG);
        scroll.addView(root);
        setContentView(scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
        // El servicio puede tardar un momento en conectarse al volver de Ajustes.
        state.postDelayed(this::refresh, 800);
    }

    private void refresh() {
        state.setText(BotService.instance != null ? "● Servicio activado" : "○ Servicio apagado");
    }

    private LinearLayout card(LinearLayout root, String title) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.rounded(this, Ui.CARD, 16));
        int pad = Ui.dp(this, 16);
        card.setPadding(pad, pad, pad, pad);
        card.addView(Ui.text(this, title, 18, Color.WHITE));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = pad;
        root.addView(card, p);
        return card;
    }

    private void askConsent() {
        new AlertDialog.Builder(this)
                .setTitle("Permiso de accesibilidad")
                .setMessage("AutoClick 2X usa el servicio de accesibilidad para:\n\n"
                        + "1. Mostrar su panel sobre otras apps.\n"
                        + "2. Capturar la pantalla mientras el bot está activo, para buscar el botón 2X.\n"
                        + "3. Tocar ese botón por ti.\n\n"
                        + "Las imágenes no salen del teléfono ni se guardan.")
                .setPositiveButton("Acepto", (d, w) ->
                        startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)))
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void openPanel() {
        if (BotService.instance == null) {
            Toast.makeText(this, "Primero activa el servicio", Toast.LENGTH_LONG).show();
            return;
        }
        BotService.instance.showPanel();
        moveTaskToBack(true);
    }

    private void turnOff() {
        if (BotService.instance != null) BotService.instance.shutDown();
        refresh();
    }
}
