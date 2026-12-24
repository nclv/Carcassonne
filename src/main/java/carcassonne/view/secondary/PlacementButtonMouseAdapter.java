package carcassonne.view.secondary;

import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

import javax.swing.SwingUtilities;

import carcassonne.control.ControllerFacade;
import carcassonne.model.MeepleKind;
import carcassonne.model.grid.GridDirection;
import carcassonne.view.util.PieceChoice;

/**
 * The class is a specific mouse adapter for a <code>PlacementButton</code>. It connects the buttons with the
 * <code>MainController</code>. The class is a subclass of <code>java.awt.event.MouseAdapter</code>.
 * @author Timur Saglam
 */
public class PlacementButtonMouseAdapter extends MouseAdapter {

    private final GridDirection direction;
    private final ControllerFacade controller;
    private final PlacementButton button;

    /**
     * Basic constructor with the button and the controller to set.
     * @param direction is the direction on a tile the adapter places meeples on.
     * @param controller sets the controller that is notified.
     * @param button is the button which uses the adapter.
     */
    public PlacementButtonMouseAdapter(GridDirection direction, ControllerFacade controller, PlacementButton button) {
        this.direction = direction;
        this.controller = controller;
        this.button = button;
    }

    /**
     * Method for processing mouse clicks on the <code>PlacementButton</code> of the class. notifies the
     * <code>MainController</code> of the class when the mouse is released over the button. Reacts on release instead of
     * click, because Swing drops the click when the mouse moves between press and release.
     * @param event is the <code>MouseEvent</code> of the release.
     */
    @Override
    public void mouseReleased(MouseEvent event) {
        if (button.isHackyEnabled() && SwingUtilities.isLeftMouseButton(event) && button.contains(event.getPoint())) {
            MeepleKind kind = kindOf(event);
            controller.requestMeeplePlacement(direction, kind, button.getCompanion(kind));
        }
    }

    /**
     * Determines which meeple a click places: the barn with control and shift, the mayor with control, the wagon with alt,
     * the large meeple with shift, otherwise the piece chosen in the placement window.
     * @param event is the click.
     * @return the kind of the meeple.
     */
    public static MeepleKind kindOf(MouseEvent event) {
        if (event.isAltDown()) {
            return MeepleKind.WAGON;
        }
        if (event.isControlDown()) {
            return event.isShiftDown() ? MeepleKind.BARN : MeepleKind.MAYOR;
        }
        return event.isShiftDown() ? MeepleKind.LARGE : PieceChoice.get();
    }

}
