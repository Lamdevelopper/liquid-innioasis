package app.liquidy1;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Bundle;

import java.util.List;

/**
 * La pantalla de inicio del Y1 (la que queda fijada con «Siempre»). No dibuja
 * nada: abre Liquid Y1 o el launcher que esté activo (el de serie, o Rockbox
 * si Better-Y cambió a él). Así se cambia de uno a otro sin volver a tocar el
 * selector de inicio. Mientras manda el otro, Atajo escucha ↩ mantenido.
 *
 * The Y1 home screen (the one pinned with «Always»). It draws nothing: it
 * opens Liquid Y1 or whichever launcher is active (the stock one, or Rockbox
 * if Better-Y switched to it). That way you can switch between them without
 * touching the home selector again. While the other one is in charge, Atajo
 * listens for a held ↩.
 */
public final class Inicio extends Activity {
    public static final String KEY = "inicio";       // "liquid" o el componente del otro launcher · "liquid" or the other launcher's component

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        Prefs.init(this);
        String target = Prefs.str(KEY, "liquid");
        if (!"liquid".equals(target) && openOther(ComponentName.unflattenFromString(target))) {
            Atajo.start(this);
        } else {
            // Sin categoría HOME: si no, Android 4.2 toma a LiquidActivity por la pantalla
            // de inicio y la reanuda directamente, sin pasar por este repartidor.
            //
            // Without the HOME category, Android 4.2 takes LiquidActivity for the home
            // screen and resumes it directly, skipping this dispatcher.
            startActivity(new Intent(this, LiquidActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
        }
        finish();
        overridePendingTransition(0, 0);
    }

    /** Abre el launcher pedido; si está desactivado (Better-Y cambió a Rockbox), el que haya. · Opens the requested launcher; if it is disabled (Better-Y switched to Rockbox), whichever is available. */
    private boolean openOther(ComponentName wanted) {
        PackageManager pm = getPackageManager();
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        List<ResolveInfo> all = pm.queryIntentActivities(home, 0);
        ActivityInfo pick = null;
        for (ResolveInfo ri : all) {
            ActivityInfo ai = ri.activityInfo;
            if (ai.packageName.equals(getPackageName())) continue;
            if (wanted != null && ai.packageName.equals(wanted.getPackageName())) { pick = ai; break; }
            if (pick == null) pick = ai;
        }
        if (pick == null) return false;
        try {
            startActivity(new Intent(home).setComponent(new ComponentName(pick.packageName, pick.name))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }
}
