package com.eteks.sweethome3d.plugin.takeoffestimator;

import com.eteks.sweethome3d.plugin.PluginAction;

/**
 * Action handler for the Takeoff & Cost Estimator plugin.
 */
public class TakeoffEstimatorAction extends PluginAction {
    private final TakeoffEstimatorPlugin plugin;

    public TakeoffEstimatorAction(TakeoffEstimatorPlugin plugin) {
        // Initialize the action with resource bundle and prefix for menu and description mappings
        super("com.eteks.sweethome3d.plugin.takeoffestimator.ApplicationPlugin", 
              "TAKEOFF_ESTIMATOR", 
              plugin.getPluginClassLoader(), 
              true);
        this.plugin = plugin;
    }

    @Override
    public void execute() {
        // Launch the estimation dialog with the current Home data model, controller, and user preferences
        TakeoffEstimatorDialog dialog = new TakeoffEstimatorDialog(plugin.getHome(), plugin.getHomeController(), plugin.getUserPreferences());
        dialog.setVisible(true);
    }
}
