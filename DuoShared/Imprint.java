package duo;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;

/** A decorative mark in the lower panel's 800 x 600 coordinate space. */
final class Imprint {
    static final String NOTICE = "双屏项目免费开源，请勿付费购买";
    static final String ADDRESS = "github.com/BaruaBee/Pal3.Unity-Duo";
    private static final float X = 729, Y = 461;
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);

    Imprint(Typeface typeface) {
        ink.setTypeface(typeface);
        ink.setTextAlign(Paint.Align.CENTER);
    }

    // Never print on the terrain. Leave room for markers at the edge too.
    static boolean fitsMap(boolean cameraUp, float zoom, float dx, float dy,
                           float right, float bottom) {
        return !cameraUp && zoom == 1 && dx == 0 && dy == 0
                && (right <= X - 64 || bottom <= Y - 90);
    }

    void draw(Canvas canvas, boolean paper) {
        canvas.save();
        canvas.translate(X, Y);
        ink.setColor(paper ? 0x3eaa301e : 0x3eff9679);
        canvas.save();
        canvas.rotate(-3);
        ink.setStyle(Paint.Style.STROKE);
        ink.setStrokeWidth(2);
        canvas.drawRoundRect(-23, -23, 23, 23, 4, 4, ink);
        ink.setStrokeWidth(1);
        canvas.drawRoundRect(-20, -20, 20, 20, 2, 2, ink);
        ink.setStyle(Paint.Style.FILL);
        ink.setTextSize(18);
        canvas.drawText("免", -9.5f, -3, ink);
        canvas.drawText("费", 9.5f, -3, ink);
        canvas.drawText("开", -9.5f, 15, ink);
        canvas.drawText("源", 9.5f, 15, ink);
        canvas.restore();
        ink.setTextSize(13);
        canvas.drawText("BaruaBee", 0, 39, ink);
        canvas.restore();
    }
}
