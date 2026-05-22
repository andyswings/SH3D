package com.eteks.sweethome3d.plugin.takeoffestimator;

import com.eteks.sweethome3d.plugin.Plugin;
import com.eteks.sweethome3d.plugin.PluginAction;

/**
 * Takeoff & Cost Estimator Plugin for Sweet Home 3D.
 */
public class TakeoffEstimatorPlugin extends Plugin {
    @Override
    public PluginAction[] getActions() {
        return new PluginAction[] { new TakeoffEstimatorAction(this) };
    }
}
