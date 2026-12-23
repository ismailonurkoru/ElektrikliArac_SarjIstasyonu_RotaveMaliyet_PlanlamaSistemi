import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.Stroke;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleFunction;
import javax.swing.JComponent;

/**
 * Harici kütüphane kullanmadan Java2D ile çizilen grafik bileşenleri.
 *  - LineChart          : çok serili çizgi grafik (log ölçek, üzerine gelince değer kutusu)
 *  - BarGroupChart      : gruplu sütun grafik
 *  - MetricBars         : tek bir metrikte algoritmaları yatay çubuklarla karşılaştırma
 *  - BatteryProfileChart: rota boyunca batarya seviyesinin değişimi (Greedy vs DP)
 */
public final class Charts {

    private Charts() {
    }

    /** Grafikte bir veri serisi. */
    public static final class Series {
        final String name;
        final Color color;
        final double[] values;
        final boolean dashed;

        public Series(String name, Color color, double[] values) {
            this(name, color, values, false);
        }

        public Series(String name, Color color, double[] values, boolean dashed) {
            this.name = name;
            this.color = color;
            this.values = values;
            this.dashed = dashed;
        }
    }

    // ======================================================================== ortak yardımcılar

    static void drawLegend(Graphics2D g2, List<Series> series, int x, int y, int maxWidth) {
        g2.setFont(UiTheme.FONT_SMALL);
        FontMetrics fm = g2.getFontMetrics();
        int cx = x;
        for (Series s : series) {
            int w = 18 + fm.stringWidth(s.name) + 16;
            if (cx + w > x + maxWidth && cx > x) {
                break;
            }
            g2.setColor(s.color);
            g2.fill(new RoundRectangle2D.Double(cx, y - 5, 14, 2.4, 2, 2));
            g2.fill(new Ellipse2D.Double(cx + 3.5, y - 7.3, 7, 7));
            g2.setColor(UiTheme.TEXT_2);
            g2.drawString(s.name, cx + 18, y);
            cx += w;
        }
    }

    static void drawTooltip(Graphics2D g2, int anchorX, int anchorY, String title, List<String> lines,
                            List<Color> colors, Rectangle bounds) {
        g2.setFont(UiTheme.FONT_SMALL_BOLD);
        FontMetrics fmB = g2.getFontMetrics();
        g2.setFont(UiTheme.FONT_SMALL);
        FontMetrics fm = g2.getFontMetrics();
        int w = fmB.stringWidth(title);
        for (String l : lines) {
            w = Math.max(w, fm.stringWidth(l) + 16);
        }
        w += 20;
        int h = 12 + 16 + lines.size() * 17 + 4;
        int x = anchorX + 14;
        int y = anchorY - h / 2;
        if (x + w > bounds.x + bounds.width) {
            x = anchorX - w - 14;
        }
        y = Math.max(bounds.y + 2, Math.min(y, bounds.y + bounds.height - h - 2));
        g2.setColor(new Color(0, 0, 0, 25));
        g2.fillRoundRect(x + 1, y + 2, w, h, 10, 10);
        g2.setColor(Color.WHITE);
        g2.fillRoundRect(x, y, w, h, 10, 10);
        g2.setColor(UiTheme.BORDER_STRONG);
        g2.drawRoundRect(x, y, w, h, 10, 10);
        g2.setColor(UiTheme.TEXT);
        g2.setFont(UiTheme.FONT_SMALL_BOLD);
        g2.drawString(title, x + 10, y + 19);
        g2.setFont(UiTheme.FONT_SMALL);
        for (int i = 0; i < lines.size(); i++) {
            int ly = y + 19 + 17 * (i + 1);
            if (colors != null && i < colors.size() && colors.get(i) != null) {
                g2.setColor(colors.get(i));
                g2.fillOval(x + 10, ly - 8, 8, 8);
            }
            g2.setColor(UiTheme.TEXT);
            g2.drawString(lines.get(i), x + 24, ly);
        }
    }

    static void drawEmpty(Graphics2D g2, int w, int h, String msg) {
        g2.setFont(UiTheme.FONT_SMALL);
        g2.setColor(UiTheme.TEXT_3);
        FontMetrics fm = g2.getFontMetrics();
        g2.drawString(msg, Math.max(8, (w - fm.stringWidth(msg)) / 2), h / 2);
    }

    /** "Güzel" eksen adımı: 1, 2, 2.5, 5 x 10^n */
    static double niceStep(double range, int targetTicks) {
        if (range <= 0) {
            return 1;
        }
        double raw = range / targetTicks;
        double mag = Math.pow(10, Math.floor(Math.log10(raw)));
        double norm = raw / mag;
        double nice = norm < 1.5 ? 1 : norm < 2.25 ? 2 : norm < 3.5 ? 2.5 : norm < 7.5 ? 5 : 10;
        return nice * mag;
    }

    static String compact(double v) {
        double a = Math.abs(v);
        if (a >= 1_000_000) {
            return UiTheme.fmt(v / 1_000_000, a >= 10_000_000 ? 0 : 1) + " mn";
        }
        if (a >= 10_000) {
            return UiTheme.fmt(v / 1000, 0) + " bin";
        }
        if (a >= 100) {
            return UiTheme.fmt(v, 0);
        }
        if (a >= 10) {
            return UiTheme.fmt(v, 1);
        }
        if (a >= 1) {
            return UiTheme.fmt(v, 2);
        }
        if (a == 0) {
            return "0";
        }
        return UiTheme.fmt(v, 3);
    }

    // ======================================================================== LineChart

    public static class LineChart extends JComponent {
        private List<String> xLabels = new ArrayList<>();
        private List<Series> series = new ArrayList<>();
        private boolean logY;
        private String yTitle = "";
        private String emptyMessage = "Veri yok";
        private DoubleFunction<String> valueFormat = Charts::compact;
        private int hoverIndex = -1;
        private final Rectangle plot = new Rectangle();

        public LineChart() {
            setPreferredSize(new Dimension(420, 240));
            setOpaque(false);
            MouseAdapter ma = new MouseAdapter() {
                @Override
                public void mouseMoved(MouseEvent e) {
                    int idx = -1;
                    if (!xLabels.isEmpty() && plot.width > 0 && plot.contains(e.getPoint().x, plot.y + 1)) {
                        double step = xLabels.size() > 1 ? plot.width / (double) (xLabels.size() - 1) : 0;
                        idx = step > 0 ? (int) Math.round((e.getX() - plot.x) / step) : 0;
                        idx = Math.max(0, Math.min(xLabels.size() - 1, idx));
                    }
                    if (idx != hoverIndex) {
                        hoverIndex = idx;
                        repaint();
                    }
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hoverIndex = -1;
                    repaint();
                }
            };
            addMouseListener(ma);
            addMouseMotionListener(ma);
        }

        public LineChart setData(List<String> xLabels, List<Series> series) {
            this.xLabels = xLabels;
            this.series = series;
            repaint();
            return this;
        }

        public LineChart setLogY(boolean logY) {
            this.logY = logY;
            return this;
        }

        public LineChart setYTitle(String t) {
            this.yTitle = t;
            return this;
        }

        public LineChart setEmptyMessage(String m) {
            this.emptyMessage = m;
            return this;
        }

        public LineChart setValueFormat(DoubleFunction<String> f) {
            this.valueFormat = f;
            return this;
        }

        private double tr(double v) {
            return logY ? Math.log10(Math.max(v, 1e-9)) : v;
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = UiTheme.hq(g);
            int w = getWidth();
            int h = getHeight();
            if (series.isEmpty() || xLabels.isEmpty()) {
                drawEmpty(g2, w, h, emptyMessage);
                g2.dispose();
                return;
            }
            drawLegend(g2, series, 4, 12, w - 8);

            double min = Double.POSITIVE_INFINITY;
            double max = Double.NEGATIVE_INFINITY;
            for (Series s : series) {
                for (double v : s.values) {
                    if (Double.isNaN(v) || (logY && v <= 0)) {
                        continue;
                    }
                    min = Math.min(min, tr(v));
                    max = Math.max(max, tr(v));
                }
            }
            if (min == Double.POSITIVE_INFINITY) {
                drawEmpty(g2, w, h, emptyMessage);
                g2.dispose();
                return;
            }
            List<Double> ticks = new ArrayList<>();
            if (logY) {
                min = Math.floor(min);
                max = Math.ceil(max);
                if (max == min) {
                    max = min + 1;
                }
                for (double t = min; t <= max + 1e-9; t++) {
                    ticks.add(t);
                }
            } else {
                min = Math.min(0, min);
                double step = niceStep(max - min, 4);
                max = Math.ceil(max / step) * step;
                if (max <= min) {
                    max = min + step;
                }
                for (double t = min; t <= max + 1e-9; t += step) {
                    ticks.add(t);
                }
            }

            g2.setFont(UiTheme.FONT_TINY);
            FontMetrics fm = g2.getFontMetrics();
            int yLabelW = 0;
            for (double t : ticks) {
                yLabelW = Math.max(yLabelW, fm.stringWidth(valueFormat.apply(logY ? Math.pow(10, t) : t)));
            }
            int left = yLabelW + 12;
            int top = 30 + (yTitle.isEmpty() ? 0 : 14);
            int bottom = 24;
            int right = Math.max(16, fm.stringWidth(xLabels.get(xLabels.size() - 1)) / 2 + 6);
            plot.setBounds(left, top, Math.max(10, w - left - right), Math.max(10, h - top - bottom));

            if (!yTitle.isEmpty()) {
                g2.setColor(UiTheme.TEXT_3);
                g2.drawString(yTitle + (logY ? "  (log ölçek)" : ""), 4, top - 8);
            }
            // Izgara + y etiketleri
            for (double t : ticks) {
                int y = yOf(t, min, max);
                g2.setColor(UiTheme.GRID);
                g2.drawLine(plot.x, y, plot.x + plot.width, y);
                String lab = valueFormat.apply(logY ? Math.pow(10, t) : t);
                g2.setColor(UiTheme.TEXT_3);
                g2.drawString(lab, plot.x - 8 - fm.stringWidth(lab), y + 4);
            }
            g2.setColor(UiTheme.BORDER_STRONG);
            g2.drawLine(plot.x, plot.y + plot.height, plot.x + plot.width, plot.y + plot.height);

            // X etiketleri
            int n = xLabels.size();
            for (int i = 0; i < n; i++) {
                int x = xOf(i, n);
                String lab = xLabels.get(i);
                g2.setColor(i == hoverIndex ? UiTheme.TEXT : UiTheme.TEXT_2);
                g2.drawString(lab, x - fm.stringWidth(lab) / 2, plot.y + plot.height + 16);
            }

            // Hover kılavuz çizgisi
            if (hoverIndex >= 0) {
                int x = xOf(hoverIndex, n);
                g2.setColor(UiTheme.BORDER_STRONG);
                g2.setStroke(new BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 1f, new float[]{3, 3}, 0));
                g2.drawLine(x, plot.y, x, plot.y + plot.height);
            }

            // Seriler
            for (Series s : series) {
                Path2D path = new Path2D.Double();
                boolean penDown = false;
                for (int i = 0; i < n && i < s.values.length; i++) {
                    double v = s.values[i];
                    if (Double.isNaN(v) || (logY && v <= 0)) {
                        penDown = false;
                        continue;
                    }
                    double x = xOf(i, n);
                    double y = yOfD(tr(v), min, max);
                    if (!penDown) {
                        path.moveTo(x, y);
                        penDown = true;
                    } else {
                        path.lineTo(x, y);
                    }
                }
                g2.setColor(s.color);
                Stroke st = s.dashed
                        ? new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1f, new float[]{6, 5}, 0)
                        : new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
                g2.setStroke(st);
                g2.draw(path);
                g2.setStroke(new BasicStroke(2f));
                for (int i = 0; i < n && i < s.values.length; i++) {
                    double v = s.values[i];
                    if (Double.isNaN(v) || (logY && v <= 0)) {
                        continue;
                    }
                    double x = xOf(i, n);
                    double y = yOfD(tr(v), min, max);
                    double r = (i == hoverIndex) ? 5.5 : 4;
                    g2.setColor(Color.WHITE);
                    g2.fill(new Ellipse2D.Double(x - r - 1.5, y - r - 1.5, 2 * r + 3, 2 * r + 3));
                    g2.setColor(s.color);
                    g2.fill(new Ellipse2D.Double(x - r, y - r, 2 * r, 2 * r));
                }
            }

            if (hoverIndex >= 0) {
                List<String> lines = new ArrayList<>();
                List<Color> colors = new ArrayList<>();
                for (Series s : series) {
                    double v = hoverIndex < s.values.length ? s.values[hoverIndex] : Double.NaN;
                    lines.add(s.name + ":  " + (Double.isNaN(v) ? "hesaplanamadı" : valueFormat.apply(v)));
                    colors.add(s.color);
                }
                drawTooltip(g2, xOf(hoverIndex, n), plot.y + plot.height / 2, xLabels.get(hoverIndex), lines,
                        colors, new Rectangle(0, 0, w, h));
            }
            g2.dispose();
        }

        private int xOf(int i, int n) {
            if (n <= 1) {
                return plot.x + plot.width / 2;
            }
            return plot.x + (int) Math.round(i * plot.width / (double) (n - 1));
        }

        private int yOf(double t, double min, double max) {
            return (int) Math.round(yOfD(t, min, max));
        }

        private double yOfD(double t, double min, double max) {
            return plot.y + plot.height - (t - min) / (max - min) * plot.height;
        }
    }

    // ======================================================================== BarGroupChart

    public static class BarGroupChart extends JComponent {
        private List<String> categories = new ArrayList<>();
        private List<Series> series = new ArrayList<>();
        private String yTitle = "";
        private DoubleFunction<String> valueFormat = Charts::compact;
        private List<String> annotations; // her kategori için üstte gösterilecek ek metin (ör. "+%31")
        private Color annotationColor = UiTheme.TEXT_2;
        private int hover = -1;
        private final Rectangle plot = new Rectangle();

        public BarGroupChart() {
            setPreferredSize(new Dimension(420, 240));
            setOpaque(false);
            MouseAdapter ma = new MouseAdapter() {
                @Override
                public void mouseMoved(MouseEvent e) {
                    int idx = -1;
                    if (!categories.isEmpty() && plot.width > 0 && e.getX() >= plot.x && e.getX() <= plot.x + plot.width) {
                        idx = (int) ((e.getX() - plot.x) / (plot.width / (double) categories.size()));
                        idx = Math.max(0, Math.min(categories.size() - 1, idx));
                    }
                    if (idx != hover) {
                        hover = idx;
                        repaint();
                    }
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hover = -1;
                    repaint();
                }
            };
            addMouseListener(ma);
            addMouseMotionListener(ma);
        }

        public BarGroupChart setData(List<String> categories, List<Series> series) {
            this.categories = categories;
            this.series = series;
            repaint();
            return this;
        }

        public BarGroupChart setAnnotations(List<String> ann, Color color) {
            this.annotations = ann;
            this.annotationColor = color;
            return this;
        }

        public BarGroupChart setYTitle(String t) {
            this.yTitle = t;
            return this;
        }

        public BarGroupChart setValueFormat(DoubleFunction<String> f) {
            this.valueFormat = f;
            return this;
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = UiTheme.hq(g);
            int w = getWidth();
            int h = getHeight();
            if (series.isEmpty() || categories.isEmpty()) {
                drawEmpty(g2, w, h, "Veri yok");
                g2.dispose();
                return;
            }
            drawLegend(g2, series, 4, 12, w - 8);
            double max = 0;
            for (Series s : series) {
                for (double v : s.values) {
                    if (!Double.isNaN(v)) {
                        max = Math.max(max, v);
                    }
                }
            }
            double step = niceStep(max, 4);
            max = Math.max(step, Math.ceil(max * 1.12 / step) * step);

            g2.setFont(UiTheme.FONT_TINY);
            FontMetrics fm = g2.getFontMetrics();
            int yLabelW = fm.stringWidth(valueFormat.apply(max));
            int left = yLabelW + 12;
            int top = 30 + (yTitle.isEmpty() ? 0 : 14);
            plot.setBounds(left, top, Math.max(10, w - left - 10), Math.max(10, h - top - 24));
            if (!yTitle.isEmpty()) {
                g2.setColor(UiTheme.TEXT_3);
                g2.drawString(yTitle, 4, top - 8);
            }
            for (double t = 0; t <= max + 1e-9; t += step) {
                int y = (int) Math.round(plot.y + plot.height - t / max * plot.height);
                g2.setColor(UiTheme.GRID);
                g2.drawLine(plot.x, y, plot.x + plot.width, y);
                String lab = valueFormat.apply(t);
                g2.setColor(UiTheme.TEXT_3);
                g2.drawString(lab, plot.x - 8 - fm.stringWidth(lab), y + 4);
            }

            int nC = categories.size();
            int nS = series.size();
            double groupW = plot.width / (double) nC;
            double barW = Math.min(30, (groupW * 0.62 - (nS - 1) * 2) / nS);
            double groupBarsW = nS * barW + (nS - 1) * 2;
            for (int c = 0; c < nC; c++) {
                double gx = plot.x + c * groupW;
                if (c == hover) {
                    g2.setColor(UiTheme.alpha(UiTheme.BG_MUTED, 200));
                    g2.fillRoundRect((int) gx + 2, plot.y, (int) groupW - 4, plot.height, 8, 8);
                }
                double bx = gx + (groupW - groupBarsW) / 2;
                for (int s = 0; s < nS; s++) {
                    double v = c < series.get(s).values.length ? series.get(s).values[c] : Double.NaN;
                    if (Double.isNaN(v)) {
                        continue;
                    }
                    double bh = v / max * plot.height;
                    double x = bx + s * (barW + 2);
                    double y = plot.y + plot.height - bh;
                    g2.setColor(series.get(s).color);
                    Path2D bar = new Path2D.Double();
                    double r = Math.min(4, Math.min(barW / 2, bh));
                    bar.moveTo(x, plot.y + plot.height);
                    bar.lineTo(x, y + r);
                    bar.quadTo(x, y, x + r, y);
                    bar.lineTo(x + barW - r, y);
                    bar.quadTo(x + barW, y, x + barW, y + r);
                    bar.lineTo(x + barW, plot.y + plot.height);
                    bar.closePath();
                    g2.fill(bar);
                }
                if (annotations != null && c < annotations.size() && annotations.get(c) != null) {
                    double top0 = Double.MAX_VALUE;
                    for (Series s : series) {
                        double v = c < s.values.length ? s.values[c] : Double.NaN;
                        if (!Double.isNaN(v)) {
                            top0 = Math.min(top0, plot.y + plot.height - v / max * plot.height);
                        }
                    }
                    String a = annotations.get(c);
                    g2.setFont(UiTheme.FONT_SMALL_BOLD);
                    g2.setColor(annotationColor);
                    FontMetrics fmA = g2.getFontMetrics();
                    g2.drawString(a, (int) (gx + groupW / 2 - fmA.stringWidth(a) / 2.0), (int) top0 - 6);
                    g2.setFont(UiTheme.FONT_TINY);
                }
                String lab = categories.get(c);
                g2.setColor(c == hover ? UiTheme.TEXT : UiTheme.TEXT_2);
                g2.drawString(lab, (int) (gx + groupW / 2 - fm.stringWidth(lab) / 2.0), plot.y + plot.height + 16);
            }
            g2.setColor(UiTheme.BORDER_STRONG);
            g2.drawLine(plot.x, plot.y + plot.height, plot.x + plot.width, plot.y + plot.height);

            if (hover >= 0) {
                List<String> lines = new ArrayList<>();
                List<Color> colors = new ArrayList<>();
                for (Series s : series) {
                    double v = hover < s.values.length ? s.values[hover] : Double.NaN;
                    lines.add(s.name + ":  " + (Double.isNaN(v) ? "–" : valueFormat.apply(v)));
                    colors.add(s.color);
                }
                if (annotations != null && hover < annotations.size() && annotations.get(hover) != null) {
                    lines.add("Fark: " + annotations.get(hover));
                    colors.add(null);
                }
                int ax = (int) (plot.x + (hover + 0.5) * groupW);
                drawTooltip(g2, ax, plot.y + plot.height / 2, categories.get(hover), lines, colors,
                        new Rectangle(0, 0, w, h));
            }
            g2.dispose();
        }
    }

    // ======================================================================== MetricBars

    /**
     * Tek bir metrik için algoritmaları yatay çubuklarla karşılaştırır.
     * Örn. "Taranan düğüm": Dijkstra ████████ 999 | A* ██████ 857 | Bellman-Ford ████████████ 31.000
     */
    public static class MetricBars extends JComponent {
        private String title = "";
        private String hint = "";
        private String[] names = new String[0];
        private Color[] colors = new Color[0];
        private double[] values = new double[0];
        private String[] labels = new String[0];
        private boolean lowerIsBetter = true;

        public MetricBars() {
            setOpaque(false);
        }

        public void setData(String title, String hint, String[] names, Color[] colors, double[] values,
                            String[] labels, boolean lowerIsBetter) {
            this.title = title;
            this.hint = hint;
            this.names = names;
            this.colors = colors;
            this.values = values;
            this.labels = labels;
            this.lowerIsBetter = lowerIsBetter;
            revalidate();
            repaint();
        }

        @Override
        public Dimension getPreferredSize() {
            return new Dimension(260, 30 + names.length * 26 + 4);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = UiTheme.hq(g);
            int w = getWidth();
            g2.setFont(UiTheme.FONT_SMALL_BOLD);
            g2.setColor(UiTheme.TEXT);
            g2.drawString(title, 0, 14);
            if (!hint.isEmpty()) {
                int tw = g2.getFontMetrics().stringWidth(title);
                g2.setFont(UiTheme.FONT_TINY);
                g2.setColor(UiTheme.TEXT_3);
                g2.drawString(hint, tw + 8, 14);
            }
            if (names.length == 0) {
                g2.dispose();
                return;
            }
            double max = 0;
            int best = -1;
            for (int i = 0; i < values.length; i++) {
                max = Math.max(max, values[i]);
                if (best < 0 || (lowerIsBetter ? values[i] < values[best] : values[i] > values[best])) {
                    best = i;
                }
            }
            boolean allEqual = true;
            for (double v : values) {
                if (Math.abs(v - values[0]) > 1e-9 * Math.max(1, Math.abs(values[0]))) {
                    allEqual = false;
                }
            }
            g2.setFont(UiTheme.FONT_SMALL);
            FontMetrics fm = g2.getFontMetrics();
            int nameW = 0;
            int valW = 0;
            for (int i = 0; i < names.length; i++) {
                nameW = Math.max(nameW, fm.stringWidth(names[i]));
                valW = Math.max(valW, fm.stringWidth(labels[i]) + 4);
            }
            int barX = nameW + 10;
            int barMax = Math.max(20, w - barX - valW - 8);
            for (int i = 0; i < names.length; i++) {
                int y = 26 + i * 26;
                g2.setColor(UiTheme.TEXT_2);
                g2.setFont(i == best && !allEqual ? UiTheme.FONT_SMALL_BOLD : UiTheme.FONT_SMALL);
                g2.drawString(names[i], 0, y + 13);
                g2.setColor(UiTheme.BG_MUTED);
                g2.fillRoundRect(barX, y + 3, barMax, 12, 6, 6);
                double frac = max > 0 ? values[i] / max : 0;
                int bw = (int) Math.max(values[i] > 0 ? 4 : 0, Math.round(frac * barMax));
                g2.setColor(colors[i]);
                g2.fillRoundRect(barX, y + 3, bw, 12, 6, 6);
                g2.setColor(UiTheme.TEXT);
                g2.setFont(i == best && !allEqual ? UiTheme.FONT_SMALL_BOLD : UiTheme.FONT_SMALL);
                g2.drawString(labels[i], barX + barMax + 8, y + 13);
            }
            g2.dispose();
        }
    }

    // ======================================================================== BatteryProfileChart

    /**
     * Rota boyunca batarya seviyesi: her durakta varış seviyesi -> (şarj varsa) dikey sıçrama -> sonraki
     * durağa doğru iniş. Greedy ve DP aynı grafikte çizilir; nerede ve ne kadar şarj aldıkları görülür.
     */
    public static class BatteryProfileChart extends JComponent {
        private List<String> stopNames = new ArrayList<>();
        private final List<ChargingPlanResult> plans = new ArrayList<>();
        private final List<Color> colors = new ArrayList<>();
        private final List<String> names = new ArrayList<>();
        private double capacity = 60;
        private int hover = -1;
        private final Rectangle plot = new Rectangle();

        public BatteryProfileChart() {
            setPreferredSize(new Dimension(380, 200));
            setOpaque(false);
            MouseAdapter ma = new MouseAdapter() {
                @Override
                public void mouseMoved(MouseEvent e) {
                    int idx = -1;
                    int n = stopNames.size();
                    if (n > 1 && plot.width > 0 && e.getX() >= plot.x - 6 && e.getX() <= plot.x + plot.width + 6) {
                        idx = (int) Math.round((e.getX() - plot.x) / (plot.width / (double) (n - 1)));
                        idx = Math.max(0, Math.min(n - 1, idx));
                    }
                    if (idx != hover) {
                        hover = idx;
                        repaint();
                    }
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hover = -1;
                    repaint();
                }
            };
            addMouseListener(ma);
            addMouseMotionListener(ma);
        }

        public void setData(List<String> stopNames, double capacity, List<ChargingPlanResult> planList,
                            List<String> planNames, List<Color> planColors) {
            this.stopNames = stopNames;
            this.capacity = capacity;
            plans.clear();
            names.clear();
            colors.clear();
            for (int i = 0; i < planList.size(); i++) {
                if (planList.get(i) != null && planList.get(i).isFeasible()) {
                    plans.add(planList.get(i));
                    names.add(planNames.get(i));
                    colors.add(planColors.get(i));
                }
            }
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = UiTheme.hq(g);
            int w = getWidth();
            int h = getHeight();
            int n = stopNames.size();
            if (plans.isEmpty() || n < 2) {
                drawEmpty(g2, w, h, "Geçerli bir şarj planı yok");
                g2.dispose();
                return;
            }
            List<Series> legend = new ArrayList<>();
            for (int i = 0; i < plans.size(); i++) {
                legend.add(new Series(names.get(i), colors.get(i), new double[0]));
            }
            drawLegend(g2, legend, 4, 12, w - 8);

            g2.setFont(UiTheme.FONT_TINY);
            FontMetrics fm = g2.getFontMetrics();
            String capLab = UiTheme.fmt(capacity, 0);
            int left = fm.stringWidth(capLab) + 14;
            plot.setBounds(left, 40, Math.max(10, w - left - 12), Math.max(10, h - 40 - 22));

            // Izgara: 0, %50, %100
            for (double frac : new double[]{0, 0.5, 1}) {
                int y = (int) (plot.y + plot.height - frac * plot.height);
                g2.setColor(frac == 1 ? UiTheme.BORDER_STRONG : UiTheme.GRID);
                if (frac == 1) {
                    g2.setStroke(new BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 1f, new float[]{4, 4}, 0));
                }
                g2.drawLine(plot.x, y, plot.x + plot.width, y);
                g2.setStroke(new BasicStroke(1f));
                String lab = UiTheme.fmt(capacity * frac, 0);
                g2.setColor(UiTheme.TEXT_3);
                g2.drawString(lab, plot.x - 6 - fm.stringWidth(lab), y + 4);
            }
            g2.setColor(UiTheme.TEXT_3);
            g2.drawString("kWh", 4, plot.y - 8);
            g2.drawString("kapasite", plot.x + plot.width - fm.stringWidth("kapasite"), plot.y - 4);

            // x etiketleri: başlangıç ve varış + sığarsa aradakiler
            int maxLabels = Math.max(2, plot.width / 70);
            int stride = Math.max(1, (int) Math.ceil((n - 1) / (double) (maxLabels - 1)));
            for (int i = 0; i < n; i++) {
                boolean show = (i == n - 1) || (i % stride == 0 && (i == 0 || (n - 1 - i) >= stride * 0.6));
                if (!show) {
                    continue;
                }
                String lab = shortName(stopNames.get(i));
                int x = xOf(i, n);
                int lw = fm.stringWidth(lab);
                int lx = i == 0 ? x - 4 : (i == n - 1 ? x - lw + 4 : x - lw / 2);
                g2.setColor(UiTheme.TEXT_2);
                g2.drawString(lab, lx, plot.y + plot.height + 15);
            }

            if (hover >= 0) {
                int x = xOf(hover, n);
                g2.setColor(UiTheme.BORDER_STRONG);
                g2.setStroke(new BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 1f, new float[]{3, 3}, 0));
                g2.drawLine(x, plot.y, x, plot.y + plot.height);
                g2.setStroke(new BasicStroke(1f));
            }

            for (int p = 0; p < plans.size(); p++) {
                List<ChargingPlanResult.ChargingStop> stops = plans.get(p).getStops();
                Path2D path = new Path2D.Double();
                double off = (p - (plans.size() - 1) / 2.0) * 1.2; // üst üste binmeyi azaltmak için küçük kayma
                for (int i = 0; i < stops.size(); i++) {
                    ChargingPlanResult.ChargingStop s = stops.get(i);
                    double x = xOf(i, n);
                    double yArr = yOf(s.getArrivalBatteryKwh()) + off;
                    double yDep = yOf(s.getDepartureBatteryKwh()) + off;
                    if (i == 0) {
                        path.moveTo(x, yArr);
                    } else {
                        path.lineTo(x, yArr);
                    }
                    if (i < stops.size() - 1) {
                        path.lineTo(x, yDep);
                    }
                }
                g2.setColor(colors.get(p));
                g2.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g2.draw(path);
                // Şarj noktaları: dolu daire
                for (int i = 0; i < stops.size(); i++) {
                    ChargingPlanResult.ChargingStop s = stops.get(i);
                    if (s.getChargedKwh() > 0) {
                        double x = xOf(i, n);
                        double y = yOf(s.getDepartureBatteryKwh()) + off;
                        g2.setColor(Color.WHITE);
                        g2.fill(new Ellipse2D.Double(x - 5.5, y - 5.5, 11, 11));
                        g2.setColor(colors.get(p));
                        g2.fill(new Ellipse2D.Double(x - 4, y - 4, 8, 8));
                    }
                }
            }

            if (hover >= 0) {
                List<String> lines = new ArrayList<>();
                List<Color> cs = new ArrayList<>();
                for (int p = 0; p < plans.size(); p++) {
                    ChargingPlanResult.ChargingStop s = plans.get(p).getStops().get(hover);
                    String txt = names.get(p) + ": varış " + UiTheme.fmt(s.getArrivalBatteryKwh(), 0) + " kWh";
                    if (s.getChargedKwh() > 0) {
                        txt += ", +" + UiTheme.fmt(s.getChargedKwh(), 0) + " kWh şarj (" + UiTheme.fmt(s.getStopCostTl(), 0) + " TL)";
                    }
                    lines.add(txt);
                    cs.add(colors.get(p));
                }
                drawTooltip(g2, xOf(hover, n), plot.y + plot.height / 2, shortName(stopNames.get(hover)),
                        lines, cs, new Rectangle(0, 0, w, h));
            }
            g2.dispose();
        }

        private int xOf(int i, int n) {
            return plot.x + (int) Math.round(i * plot.width / (double) (n - 1));
        }

        private double yOf(double kwh) {
            return plot.y + plot.height - (kwh / Math.max(1, capacity)) * plot.height;
        }
    }

    public static String shortName(String fullName) {
        int idx = fullName.indexOf('(');
        return idx > 0 ? fullName.substring(0, idx).trim() : fullName;
    }

    static Line2D line(double x1, double y1, double x2, double y2) {
        return new Line2D.Double(x1, y1, x2, y2);
    }
}
