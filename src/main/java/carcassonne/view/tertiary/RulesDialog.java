package carcassonne.view.tertiary;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Window;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JEditorPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.UIManager;
import javax.swing.text.html.HTMLEditorKit;
import javax.swing.text.html.StyleSheet;

import carcassonne.settings.GameSettings;
import carcassonne.util.Messages;
import carcassonne.view.util.RulesText;
import carcassonne.view.util.TextScale;

/**
 * The window that explains the rules of the game that is set up, see {@link RulesText}. It stays open while the player
 * plays and shows the rules of the current settings every time it is opened.
 */
public class RulesDialog extends JDialog {
    private static final long serialVersionUID = 4152087634610272431L;
    private static final int WIDTH = 560;
    private static final int HEIGHT = 520;
    private static final int PADDING = 8;

    private final transient GameSettings settings;
    private final JEditorPane page;

    /**
     * Creates the window, which is not visible yet.
     * @param owner is the window the dialog belongs to.
     * @param settings are the settings of the game, read every time the window is opened.
     */
    public RulesDialog(Window owner, GameSettings settings) {
        super(owner, Messages.get("rules.title"), ModalityType.MODELESS);
        this.settings = settings;
        page = new JEditorPane();
        page.setEditorKit(createEditorKit());
        page.setEditable(false);
        page.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE);
        page.setFont(UIManager.getFont("Label.font"));
        page.setBorder(BorderFactory.createEmptyBorder(PADDING, PADDING, PADDING, PADDING));
        JScrollPane scrollPane = new JScrollPane(page);
        scrollPane.setPreferredSize(new Dimension(TextScale.scaled(WIDTH), TextScale.scaled(HEIGHT)));
        JButton close = new JButton(Messages.get("settings.close"));
        close.addActionListener(_ -> setVisible(false));
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttons.add(close);
        getContentPane().add(scrollPane, BorderLayout.CENTER);
        getContentPane().add(buttons, BorderLayout.SOUTH);
        getRootPane().setDefaultButton(close);
        pack();
    }

    /**
     * Shows the rules of the current settings and brings the window to the front.
     * @param relativeTo is the component the window is placed over when it was not visible.
     */
    public void open(Component relativeTo) {
        page.setText(RulesText.html(settings));
        page.setCaretPosition(0);
        if (!isVisible()) {
            setLocationRelativeTo(relativeTo);
        }
        setVisible(true);
        toFront();
    }

    // its own style sheet, because the default one is shared by every HTML component
    private static HTMLEditorKit createEditorKit() {
        HTMLEditorKit kit = new HTMLEditorKit();
        StyleSheet styles = new StyleSheet();
        styles.addStyleSheet(kit.getStyleSheet());
        styles.addRule("body { margin: 0px; }");
        styles.addRule("p { margin-top: 0px; margin-bottom: " + TextScale.scaled(4) + "px; }");
        styles.addRule("h3 { font-size: 125%; margin-top: " + TextScale.scaled(14) + "px; margin-bottom: " + TextScale.scaled(2) + "px; }");
        styles.addRule("ul { margin-left: " + TextScale.scaled(18) + "px; margin-top: 0px; margin-bottom: 0px; }");
        styles.addRule("li { margin-top: 0px; margin-bottom: " + TextScale.scaled(5) + "px; }");
        kit.setStyleSheet(styles);
        return kit;
    }
}
