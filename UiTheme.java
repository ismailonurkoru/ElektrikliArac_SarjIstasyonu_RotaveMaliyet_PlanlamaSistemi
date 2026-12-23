import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Path2D;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.JTableHeader;

/**
 * Uygulamanın tek görsel dil kaynağı: renkler, yazı tipleri ve yeniden kullanılabilir bileşenler.
 *
 * Renk kuralı: her algoritmanın UYGULAMA BOYUNCA tek bir rengi vardır (harita, grafik, kart, tablo).
 *   Dijkstra = turuncu, A* = mavi, Bellman-Ford = camgöbeği, Greedy = kırmızı, DP = yeşil.
 * Bu renkler renk körlüğü (CVD) ayrımı açısından doğrulanmış bir paletten seçildi.
 */
public final class UiTheme {

    // ---- Zemin ve yüzeyler
    public static final Color BG_APP = new Color(0xD3DAE6);
    public static final Color BG_CARD = new Color(0xF7F8FA);
    /** Üst çubuk: koyu zemin, içeriği çerçeveler. */
    public static final Color BG_BAR = new Color(0x16233F);
    public static final Color ON_BAR = new Color(0xDCE4F3);
    public static final Color BG_SOFT = new Color(0xE8ECF3);
    public static final Color BG_MUTED = new Color(0xDAE1EB);
    public static final Color BORDER = new Color(0xC3CCDA);
    public static final Color BORDER_STRONG = new Color(0x8F9BAE);
    public static final Color GRID = new Color(0xD9DFE9);

    // ---- Metin
    public static final Color TEXT = new Color(0x0E1625);
    public static final Color TEXT_2 = new Color(0x344054);
    public static final Color TEXT_3 = new Color(0x525D70);

    // ---- Marka / durum
    public static final Color PRIMARY = new Color(0x2348C4);
    public static final Color PRIMARY_SOFT = new Color(0xDAE4FC);
    public static final Color SUCCESS = new Color(0x0A6B30);
    public static final Color SUCCESS_SOFT = new Color(0xD6EFDF);
    public static final Color WARNING = new Color(0x8F3F04);
    public static final Color WARNING_SOFT = new Color(0xFBE6C8);
    public static final Color DANGER = new Color(0xB31B28);
    public static final Color DANGER_SOFT = new Color(0xF9DADA);

    // ---- Algoritma kimlik renkleri (doğrulanmış palet)
    public static final Color C_DIJKSTRA = new Color(0xE0620D);
    public static final Color C_ASTAR = new Color(0x257DE0);
    public static final Color C_BELLMAN = new Color(0x00A383);
    public static final Color C_GREEDY = new Color(0xEC4647);
    public static final Color C_DP = new Color(0x008A17);
    public static final Color C_BACKTRACK = new Color(0x6A4CE2);

    // ---- Harita
    public static final Color MAP_START = new Color(0x2F5BEA);
    public static final Color MAP_TARGET = new Color(0xD92D3A);

    // Yaygın eski isimler (geriye uyumluluk)
    public static final Color PRIMARY_BLUE = PRIMARY;
    public static final Color EMERALD_GREEN = C_DP;
    public static final Color ROSE_RED = MAP_TARGET;
    public static final Color TEXT_PRIMARY = TEXT;
    public static final Color TEXT_SECONDARY = TEXT_2;
    public static final Color BORDER_LIGHT = BORDER;

    // ---- Yazı tipleri
    private static final String FAMILY = pickFamily();
    public static final Font FONT_H1 = font(Font.BOLD, 20);
    public static final Font FONT_H2 = font(Font.BOLD, 17);
    public static final Font FONT_H3 = font(Font.BOLD, 15);
    public static final Font FONT_BODY = font(Font.PLAIN, 14);
    public static final Font FONT_BODY_BOLD = font(Font.BOLD, 14);
    public static final Font FONT_SMALL = font(Font.PLAIN, 13);
    public static final Font FONT_SMALL_BOLD = font(Font.BOLD, 13);
    public static final Font FONT_TINY = font(Font.PLAIN, 12);
    public static final Font FONT_KPI = font(Font.BOLD, 24);
    public static final Font FONT_KPI_SMALL = font(Font.BOLD, 17);
    public static final Font FONT_MONO = new Font(Font.MONOSPACED, Font.PLAIN, 13);

    private UiTheme() {
    }

    private static String pickFamily() {
        Set<String> available = new HashSet<>(Arrays.asList(
                GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()));
        for (String f : new String[]{"Segoe UI", "Inter", "Helvetica Neue", "DejaVu Sans", "Arial"}) {
            if (available.contains(f)) {
                return f;
            }
        }
        return Font.SANS_SERIF;
    }

    public static Font font(int style, float size) {
        return new Font(FAMILY, style, Math.round(size));
    }

    public static Color alpha(Color c, int a) {
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), a);
    }

    public static Color mix(Color a, Color b, double t) {
        t = Math.max(0, Math.min(1, t));
        return new Color(
                (int) Math.round(a.getRed() + (b.getRed() - a.getRed()) * t),
                (int) Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * t),
                (int) Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * t));
    }

    public static Graphics2D hq(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g2.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        return g2;
    }

    // =====================================================================================
    // Bileşenler
    // =====================================================================================

    /** Yuvarlatılmış köşeli, ince kenarlıklı beyaz kart. */
    public static class CardPanel extends JPanel {
        private final int radius;
        private Color bgColor;
        private Color borderColor;

        public CardPanel() {
            this(14, BG_CARD, BORDER);
        }

        public CardPanel(int radius, Color bgColor) {
            this(radius, bgColor, BORDER);
        }

        public CardPanel(int radius, Color bgColor, Color borderColor) {
            this.radius = radius;
            this.bgColor = bgColor;
            this.borderColor = borderColor;
            setOpaque(false);
        }

        public void setColors(Color bg, Color border) {
            this.bgColor = bg;
            this.borderColor = border;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = hq(g);
            g2.setColor(bgColor);
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, radius, radius);
            if (borderColor != null) {
                g2.setColor(borderColor);
                g2.setStroke(new BasicStroke(1f));
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, radius, radius);
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /** Başlık + açıklama + içerik düzeninde hazır kart. */
    public static CardPanel section(String title, String subtitle, JComponent content) {
        CardPanel card = new CardPanel();
        card.setLayout(new BorderLayout(0, 10));
        card.setBorder(new EmptyBorder(14, 16, 14, 16));
        card.add(header(title, subtitle), BorderLayout.NORTH);
        if (content != null) {
            card.add(content, BorderLayout.CENTER);
        }
        return card;
    }

    public static JPanel header(String title, String subtitle) {
        JPanel p = new JPanel();
        p.setOpaque(false);
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        JLabel t = label(title, FONT_H2, TEXT);
        t.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 4, 0, 0, PRIMARY), new EmptyBorder(0, 8, 0, 0)));
        p.add(t);
        if (subtitle != null && !subtitle.isEmpty()) {
            p.add(Box.createVerticalStrut(4));
            p.add(label(subtitle, FONT_SMALL, TEXT_2));
        }
        return p;
    }

    public static JLabel label(String text, Font font, Color color) {
        JLabel l = new JLabel(text);
        l.setFont(font);
        l.setForeground(color);
        l.setAlignmentX(Component.LEFT_ALIGNMENT);
        return l;
    }

    /** Belirli genişlikte satır kaydıran HTML etiket. */
    public static JLabel wrapLabel(String html, int widthPx, Font font, Color color) {
        JLabel l = new JLabel("<html><body style='width:" + widthPx + "px'>" + html + "</body></html>");
        l.setFont(font);
        l.setForeground(color);
        l.setAlignmentX(Component.LEFT_ALIGNMENT);
        return l;
    }

    /** Düz renkli, yuvarlatılmış buton. kind: PRIMARY, SECONDARY, GHOST, SUCCESS */
    public enum ButtonKind { PRIMARY, SECONDARY, GHOST, SUCCESS }

    public static class ActionButton extends JButton {
        private Color base;
        private Color hover;
        private Color border;
        private boolean hovered;

        public ActionButton(String text, ButtonKind kind) {
            super(text);
            switch (kind) {
                case PRIMARY -> init(PRIMARY, new Color(0x2549C4), null, Color.WHITE);
                case SUCCESS -> init(C_DP, new Color(0x007012), null, Color.WHITE);
                case SECONDARY -> init(BG_CARD, BG_MUTED, BORDER_STRONG, TEXT);
                default -> init(new Color(0, 0, 0, 0), BG_MUTED, null, TEXT_2);
            }
            setFont(kind == ButtonKind.GHOST ? FONT_SMALL_BOLD : FONT_BODY_BOLD);
        }

        /** Eski API ile uyumluluk. */
        public ActionButton(String text, Color baseColor, Color textColor) {
            super(text);
            init(baseColor, baseColor.darker(), null, textColor);
            setFont(FONT_BODY_BOLD);
        }

        private void init(Color b, Color h, Color br, Color fg) {
            this.base = b;
            this.hover = h;
            this.border = br;
            setForeground(fg);
            setFocusPainted(false);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setBorder(new EmptyBorder(9, 14, 9, 14));
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    hovered = isEnabled();
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hovered = false;
                    repaint();
                }
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = hq(g);
            g2.setColor(!isEnabled() ? BG_MUTED : (hovered ? hover : base));
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 10, 10);
            if (border != null) {
                g2.setColor(border);
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 10, 10);
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /** Üst gezinme çubuğundaki sekme butonu (numara rozeti + başlık). */
    public static class NavTab extends JButton {
        private final String number;
        private boolean selected;
        private boolean hovered;
        private boolean onBar;

        /** Sekmeyi koyu üst çubuk renkleriyle çizer. */
        public NavTab onBar() {
            onBar = true;
            setSelectedTab(selected);
            return this;
        }

        public NavTab(String number, String text) {
            super(text);
            this.number = number;
            setFont(FONT_BODY_BOLD);
            setFocusPainted(false);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setBorder(new EmptyBorder(8, 40, 8, 16));
            setHorizontalAlignment(SwingConstants.LEFT);
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    hovered = true;
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hovered = false;
                    repaint();
                }
            });
        }

        public void setSelectedTab(boolean s) {
            this.selected = s;
            setForeground(s ? (onBar ? TEXT : PRIMARY) : (onBar ? ON_BAR : TEXT_2));
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = hq(g);
            if (selected) {
                g2.setColor(onBar ? BG_CARD : PRIMARY_SOFT);
                g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 12, 12);
            } else if (hovered) {
                g2.setColor(onBar ? alpha(Color.WHITE, 35) : BG_MUTED);
                g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 12, 12);
            }
            int d = 20;
            int cy = getHeight() / 2;
            g2.setColor(selected ? PRIMARY : onBar ? new Color(0x4A5B80) : TEXT_3);
            g2.fillOval(12, cy - d / 2, d, d);
            g2.setColor(Color.WHITE);
            g2.setFont(FONT_SMALL_BOLD);
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString(number, 12 + (d - fm.stringWidth(number)) / 2, cy + fm.getAscent() / 2 - 2);
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /** Küçük renkli etiket (chip): ör. "O(K·B)" veya "Dinamik Programlama". */
    public static class Chip extends JLabel {
        private final Color bg;

        public Chip(String text, Color fg, Color bg) {
            super(text);
            this.bg = bg;
            setFont(FONT_SMALL_BOLD);
            setForeground(fg);
            setBorder(new EmptyBorder(3, 9, 3, 9));
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = hq(g);
            g2.setColor(bg);
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), getHeight(), getHeight());
            g2.dispose();
            super.paintComponent(g);
        }

        @Override
        public Dimension getMaximumSize() {
            return getPreferredSize();
        }
    }

    /** Başlık / büyük değer / alt açıklama içeren gösterge kutusu. */
    public static class StatTile extends CardPanel {
        private final JLabel valueLabel;
        private final JLabel unitLabel;
        private final JLabel detailLabel;

        public StatTile(String title, Color accent) {
            super(12, BG_SOFT, null);
            setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
            setBorder(new EmptyBorder(10, 12, 10, 12));
            JPanel titleRow = new JPanel(new BorderLayout(6, 0));
            titleRow.setOpaque(false);
            titleRow.setAlignmentX(LEFT_ALIGNMENT);
            JLabel dot = new JLabel() {
                @Override
                protected void paintComponent(Graphics g) {
                    Graphics2D g2 = hq(g);
                    g2.setColor(accent);
                    g2.fillOval(0, (getHeight() - 8) / 2, 8, 8);
                    g2.dispose();
                }
            };
            dot.setPreferredSize(new Dimension(8, 8));
            titleRow.add(dot, BorderLayout.WEST);
            titleRow.add(label(title, FONT_SMALL, TEXT_2), BorderLayout.CENTER);

            JPanel valueRow = new JPanel();
            valueRow.setOpaque(false);
            valueRow.setLayout(new BoxLayout(valueRow, BoxLayout.X_AXIS));
            valueRow.setAlignmentX(LEFT_ALIGNMENT);
            valueLabel = label("–", FONT_KPI, TEXT);
            unitLabel = label("", FONT_BODY_BOLD, TEXT_2);
            unitLabel.setBorder(new EmptyBorder(6, 4, 0, 0));
            valueRow.add(valueLabel);
            valueRow.add(unitLabel);

            detailLabel = label(" ", FONT_TINY, TEXT_2);
            add(titleRow);
            add(Box.createVerticalStrut(4));
            add(valueRow);
            add(Box.createVerticalStrut(2));
            add(detailLabel);
        }

        public void set(String value, String unit, String detail) {
            valueLabel.setText(value);
            unitLabel.setText(unit == null ? "" : unit);
            detailLabel.setText(detail == null || detail.isEmpty() ? " " : detail);
        }
    }

    /** Renkli bilgi şeridi (başarı / uyarı / bilgi). */
    public static class Banner extends CardPanel {
        private final JLabel text;
        private Color accent;

        public Banner() {
            super(12, SUCCESS_SOFT, null);
            setLayout(new BorderLayout());
            setBorder(new EmptyBorder(10, 34, 10, 12));
            text = new JLabel(" ");
            text.setFont(FONT_SMALL);
            text.setForeground(TEXT);
            add(text, BorderLayout.CENTER);
            accent = SUCCESS;
        }

        public void show(String html, Color bg, Color accentColor) {
            setColors(bg, null);
            this.accent = accentColor;
            text.setText("<html>" + html + "</html>");
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = hq(g);
            int cy = 19;
            g2.setColor(accent);
            g2.fillOval(11, cy - 8, 16, 16);
            g2.setColor(Color.WHITE);
            g2.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            if (accent == SUCCESS || accent == C_DP) {
                drawCheck(g2, 19, cy, 8);
            } else {
                g2.drawLine(19, cy - 4, 19, cy + 1);
                g2.fillOval(18, cy + 3, 2, 2);
            }
            g2.dispose();
        }
    }

    /** Merkezi (cx, cy) olan s büyüklüğünde onay işareti çizer. */
    public static void drawCheck(Graphics2D g2, double cx, double cy, double s) {
        Path2D p = new Path2D.Double();
        p.moveTo(cx - s * 0.42, cy + s * 0.02);
        p.lineTo(cx - s * 0.12, cy + s * 0.32);
        p.lineTo(cx + s * 0.45, cy - s * 0.30);
        g2.draw(p);
    }

    /** Şimşek (şarj) simgesi çizer. */
    public static void drawBolt(Graphics2D g2, double x, double y, double h, Color c) {
        double w = h * 0.62;
        Path2D p = new Path2D.Double();
        p.moveTo(x + w * 0.62, y);
        p.lineTo(x, y + h * 0.58);
        p.lineTo(x + w * 0.45, y + h * 0.58);
        p.lineTo(x + w * 0.32, y + h);
        p.lineTo(x + w, y + h * 0.38);
        p.lineTo(x + w * 0.55, y + h * 0.38);
        p.closePath();
        g2.setColor(c);
        g2.fill(p);
    }

    // =====================================================================================
    // Form ve tablo stilleri
    // =====================================================================================

    public static void styleTextField(JTextField field) {
        field.setBackground(BG_CARD);
        field.setForeground(TEXT);
        field.setFont(FONT_BODY);
        field.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER_STRONG, 1, true),
                new EmptyBorder(6, 10, 6, 10)));
    }

    public static void styleSpinner(JSpinner spinner) {
        spinner.setFont(FONT_BODY);
        spinner.setBorder(BorderFactory.createLineBorder(BORDER_STRONG, 1, true));
        JComponent editor = spinner.getEditor();
        if (editor instanceof JSpinner.DefaultEditor defaultEditor) {
            JTextField tf = defaultEditor.getTextField();
            tf.setBackground(BG_CARD);
            tf.setForeground(TEXT);
            tf.setFont(FONT_BODY);
            tf.setHorizontalAlignment(SwingConstants.LEFT);
            tf.setBorder(new EmptyBorder(6, 10, 6, 6));
        }
    }

    public static void styleComboBox(JComboBox<?> combo) {
        combo.setBackground(BG_CARD);
        combo.setForeground(TEXT);
        combo.setFont(FONT_BODY);
        combo.setMaximumRowCount(16);
    }

    public static void styleTable(JTable table) {
        table.setBackground(BG_CARD);
        table.setForeground(TEXT);
        table.setFont(FONT_SMALL);
        table.setRowHeight(30);
        table.setGridColor(GRID);
        table.setShowHorizontalLines(true);
        table.setShowVerticalLines(false);
        table.setIntercellSpacing(new Dimension(0, 1));
        table.setSelectionBackground(PRIMARY_SOFT);
        table.setSelectionForeground(TEXT);
        table.setFillsViewportHeight(true);

        JTableHeader header = table.getTableHeader();
        header.setReorderingAllowed(false);
        header.setDefaultRenderer(new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object v, boolean s, boolean f, int r, int c) {
                JLabel l = (JLabel) super.getTableCellRendererComponent(t, v, false, false, r, c);
                l.setFont(FONT_SMALL_BOLD);
                l.setForeground(TEXT);
                l.setBackground(BG_MUTED);
                l.setOpaque(true);
                l.setBorder(BorderFactory.createCompoundBorder(
                        BorderFactory.createMatteBorder(0, 0, 1, 0, BORDER),
                        new EmptyBorder(0, 10, 0, 10)));
                l.setHorizontalAlignment(c == 0 ? SwingConstants.LEFT : SwingConstants.RIGHT);
                return l;
            }
        });
        header.setPreferredSize(new Dimension(header.getPreferredSize().width, 32));

        DefaultTableCellRenderer renderer = new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(
                    JTable tbl, Object value, boolean isSelected, boolean hasFocus, int row, int col) {
                Component c = super.getTableCellRendererComponent(tbl, value, isSelected, false, row, col);
                if (!isSelected) {
                    c.setBackground(BG_CARD);
                }
                c.setForeground(TEXT);
                setBorder(new EmptyBorder(0, 10, 0, 10));
                setHorizontalAlignment(col == 0 ? SwingConstants.LEFT : SwingConstants.RIGHT);
                return c;
            }
        };
        for (int i = 0; i < table.getColumnCount(); i++) {
            table.getColumnModel().getColumn(i).setCellRenderer(renderer);
        }
    }

    /** Tablo başlıklarını sola hizalar (metin ağırlıklı tablolar için). */
    public static void leftAlignHeader(JTable table) {
        table.getTableHeader().setDefaultRenderer(new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object v, boolean s, boolean f, int r, int c) {
                JLabel l = (JLabel) super.getTableCellRendererComponent(t, v, false, false, r, c);
                l.setFont(FONT_SMALL_BOLD);
                l.setForeground(TEXT);
                l.setBackground(BG_MUTED);
                l.setOpaque(true);
                l.setBorder(BorderFactory.createCompoundBorder(
                        BorderFactory.createMatteBorder(0, 0, 1, 0, BORDER),
                        new EmptyBorder(0, 10, 0, 10)));
                l.setHorizontalAlignment(SwingConstants.LEFT);
                return l;
            }
        });
    }

    public static JScrollPane wrapScroll(Component view) {
        JScrollPane scroll = new JScrollPane(view);
        scroll.setBorder(BorderFactory.createLineBorder(BORDER, 1));
        scroll.getViewport().setBackground(BG_CARD);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        return scroll;
    }

    /** Kenarlıksız, arka planı uygulamayla aynı kaydırma alanı (sayfa düzeyi için). */
    public static JScrollPane pageScroll(Component view) {
        JScrollPane scroll = new JScrollPane(view);
        scroll.setBorder(null);
        scroll.getViewport().setBackground(BG_APP);
        scroll.getVerticalScrollBar().setUnitIncrement(18);
        scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        return scroll;
    }

    /**
     * Genişliği görünüm alanına uyan, dikey kayan sayfa paneli.
     * Satırlar tam genişlikte ve tercih edilen yükseklikte alt alta dizilir. (GridBagLayout, yer
     * yetmediğinde tüm bileşenleri minimum boyuta indirdiği için özel bir düzen kullanılır.)
     */
    public static class Page extends JPanel implements javax.swing.Scrollable {
        public Page() {
            setLayout(new RowsLayout());
            setBackground(BG_APP);
            setBorder(new EmptyBorder(14, 14, 14, 14));
        }

        /** Bir sonraki satıra bileşen ekler (tam genişlik). */
        public Page addRow(JComponent c, int gapAfter) {
            c.putClientProperty("rowGap", gapAfter);
            add(c);
            return this;
        }

        /** Geriye uyumluluk: düzen zaten üst hizalı. */
        public Page finish() {
            return this;
        }

        private static final class RowsLayout implements java.awt.LayoutManager {
            @Override
            public void addLayoutComponent(String name, Component comp) {
            }

            @Override
            public void removeLayoutComponent(Component comp) {
            }

            private static int gapOf(Component c) {
                Object g = c instanceof JComponent jc ? jc.getClientProperty("rowGap") : null;
                return g instanceof Integer i ? i : 0;
            }

            @Override
            public Dimension preferredLayoutSize(java.awt.Container parent) {
                Insets in = parent.getInsets();
                int h = in.top + in.bottom;
                int w = 0;
                for (Component c : parent.getComponents()) {
                    if (!c.isVisible()) {
                        continue;
                    }
                    Dimension d = c.getPreferredSize();
                    h += d.height + gapOf(c);
                    w = Math.max(w, d.width);
                }
                return new Dimension(Math.min(w, 900) + in.left + in.right, h);
            }

            @Override
            public Dimension minimumLayoutSize(java.awt.Container parent) {
                return preferredLayoutSize(parent);
            }

            @Override
            public void layoutContainer(java.awt.Container parent) {
                Insets in = parent.getInsets();
                int y = in.top;
                int w = parent.getWidth() - in.left - in.right;
                for (Component c : parent.getComponents()) {
                    if (!c.isVisible()) {
                        continue;
                    }
                    int h = c.getPreferredSize().height;
                    c.setBounds(in.left, y, w, h);
                    y += h + gapOf(c);
                }
            }
        }

        @Override
        public Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        @Override
        public int getScrollableUnitIncrement(java.awt.Rectangle r, int o, int d) {
            return 18;
        }

        @Override
        public int getScrollableBlockIncrement(java.awt.Rectangle r, int o, int d) {
            return r.height - 40;
        }

        @Override
        public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        @Override
        public boolean getScrollableTracksViewportHeight() {
            return getParent() != null && getParent().getHeight() > getPreferredSize().height;
        }
    }

    /** Eşit genişlikte sütunlara bölünmüş satır. */
    public static JPanel columns(int gap, JComponent... items) {
        JPanel p = new JPanel(new java.awt.GridLayout(1, items.length, gap, 0));
        p.setOpaque(false);
        for (JComponent c : items) {
            p.add(c);
        }
        return p;
    }

    /** Dikey yığın (BoxLayout) — öğeler sola hizalı. */
    public static JPanel stack(int gap, JComponent... items) {
        JPanel p = new JPanel();
        p.setOpaque(false);
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        for (int i = 0; i < items.length; i++) {
            items[i].setAlignmentX(Component.LEFT_ALIGNMENT);
            p.add(items[i]);
            if (i < items.length - 1 && gap > 0) {
                p.add(Box.createVerticalStrut(gap));
            }
        }
        return p;
    }

    public static Insets pad(int all) {
        return new Insets(all, all, all, all);
    }

    // =====================================================================================
    // Biçimlendirme yardımcıları (Türkçe sayı biçimi)
    // =====================================================================================

    public static String fmt(double v, int decimals) {
        String s = String.format(java.util.Locale.forLanguageTag("tr-TR"), "%,." + decimals + "f", v);
        return s;
    }

    public static String fmtInt(long v) {
        return String.format(java.util.Locale.forLanguageTag("tr-TR"), "%,d", v);
    }

    /** Süreyi okunabilir birimle yazar: 0,042 ms / 12,4 ms / 1,25 s */
    public static String fmtMs(double ms) {
        if (ms < 0) {
            return "–";
        }
        if (ms >= 1000) {
            return fmt(ms / 1000.0, 2) + " s";
        }
        if (ms >= 10) {
            return fmt(ms, 1) + " ms";
        }
        if (ms >= 1) {
            return fmt(ms, 2) + " ms";
        }
        return fmt(ms, 3) + " ms";
    }

    public static String fmtKb(double kb) {
        if (kb >= 1024) {
            return fmt(kb / 1024.0, 1) + " MB";
        }
        return fmt(kb, kb >= 100 ? 0 : 1) + " KB";
    }
}
