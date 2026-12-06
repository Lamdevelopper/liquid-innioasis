package app.liquidy1.books;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;

/**
 * Páginas de PDF dibujadas tal cual (trazados, rellenos e imágenes) en un
 * Bitmap, para las que no traen texto: escaneos, infografías, texto en curvas.
 *
 * PDF pages drawn as-is (paths, fills and images) into a Bitmap, for those with
 * no text: scans, infographics, text as curves.
 */
public final class PdfPages {
    private PdfPages() {}

    /** true si es un PDF y la página no tiene texto que refluir pero sí algo que dibujar. · true if it is a PDF and the page has no text to reflow but something to draw. */
    public static boolean drawable(Book b, int i, CharSequence text) {
        if (!(b instanceof Pdf)) return false;
        if (text != null && text.toString().trim().length() >= 40) return false;
        return true;
    }

    /** Proporción de la página (ancho / alto). · Page aspect ratio (width / height). */
    public static float aspect(Book b, int i) {
        try {
            double[] s = ((Pdf) b).pageSize(i);
            return (float) (s[2] / Math.max(1, s[3]));
        } catch (Exception e) {
            return 0.75f;
        }
    }

    /** La página i a w píxeles de ancho (el alto sale de su proporción). · Page i at w pixels wide (height follows its aspect ratio). */
    public static Bitmap render(Book b, int i, int w) throws Exception {
        final Pdf pdf = (Pdf) b;
        double[] ps = pdf.pageSize(i);
        final float sc = (float) (w / ps[2]);
        int h = Math.max(1, (int) Math.round(ps[3] * sc));
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565);
        final Canvas c = new Canvas(bmp);
        c.drawColor(Color.WHITE);
        // De la página de PDF (y hacia arriba) a píxeles (y hacia abajo). · From the PDF page (y up) to pixels (y down).
        final Matrix base = new Matrix();
        base.setValues(new float[]{sc, 0, (float) (-ps[0] * sc), 0, -sc, (float) ((ps[1] + ps[3]) * sc), 0, 0, 1});
        final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint img = new Paint(Paint.FILTER_BITMAP_FLAG);
        pdf.paint(i, new Pdf.Painter() {
            private Matrix mat(double[] m) {
                Matrix x = new Matrix();
                x.setValues(new float[]{(float) m[0], (float) m[2], (float) m[4], (float) m[1], (float) m[3], (float) m[5], 0, 0, 1});
                x.postConcat(base);
                return x;
            }

            private Path path(double[] m, Pdf.PPath p, boolean eo) {
                Path q = new Path();
                for (double[] s : p.seg) {
                    switch ((int) s[0]) {
                        case 0: q.moveTo((float) s[1], (float) s[2]); break;
                        case 1: q.lineTo((float) s[1], (float) s[2]); break;
                        case 2: q.cubicTo((float) s[1], (float) s[2], (float) s[3], (float) s[4], (float) s[5], (float) s[6]); break;
                        default: q.close();
                    }
                }
                q.setFillType(eo ? Path.FillType.EVEN_ODD : Path.FillType.WINDING);
                q.transform(mat(m));
                return q;
            }

            @Override public void fill(double[] m, Pdf.PPath p, int argb, boolean eo) {
                fill.setStyle(Paint.Style.FILL);
                fill.setColor(argb);
                c.drawPath(path(m, p, eo), fill);
            }

            @Override public void stroke(double[] m, Pdf.PPath p, int argb, double width) {
                fill.setStyle(Paint.Style.STROKE);
                fill.setColor(argb);
                double det = Math.sqrt(Math.abs(m[0] * m[3] - m[1] * m[2]));
                fill.setStrokeWidth((float) Math.max(0.6, width * det * sc));
                c.drawPath(path(m, p, false), fill);
            }

            @Override public void image(double[] m, int[] argb, int iw, int ih) {
                Bitmap bi = Bitmap.createBitmap(argb, iw, ih, Bitmap.Config.ARGB_8888);
                Matrix x = new Matrix();
                x.setScale(1f / iw, -1f / ih);
                x.postTranslate(0, 1);
                x.postConcat(mat(m));
                c.drawBitmap(bi, x, img);
                bi.recycle();
            }

            @Override public void clip(double[] m, Pdf.PPath p, boolean eo) { c.clipPath(path(m, p, eo)); }

            @Override public void save() { c.save(); }

            @Override public void restore() { if (c.getSaveCount() > 1) c.restore(); }
        }, sc);
        return bmp;
    }
}
