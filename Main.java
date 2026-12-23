import java.util.Locale;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/**
 * Türkiye Elektrikli Araç (EV) Şarj İstasyonu Rota ve Maliyet Planlama Sistemi - Ana Giriş Noktası.
 */
public class Main {

    public static void main(String[] args) {
        Locale.setDefault(Locale.US);
        System.setProperty("awt.useSystemAAFontSettings", "on");
        System.setProperty("swing.aatext", "true");

        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {
            }
            UIManager.put("ToolTip.font", UiTheme.FONT_SMALL);
            UIManager.put("ComboBox.font", UiTheme.FONT_BODY);
            EvPlannerGUI gui = new EvPlannerGUI();
            gui.setVisible(true);
        });
    }
}