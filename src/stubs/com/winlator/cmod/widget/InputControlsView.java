package com.winlator.cmod.widget;

import android.content.Context;
import android.view.View;

import com.winlator.cmod.inputcontrols.Binding;
import com.winlator.cmod.inputcontrols.ControlsProfile;
import com.winlator.cmod.xserver.XServer;

public abstract class InputControlsView extends View {
    protected InputControlsView(Context context) {
        super(context);
    }

    public abstract ControlsProfile getProfile();
    public abstract TouchpadView getTouchpadView();
    public abstract XServer getXServer();
    public abstract void handleInputEvent(Binding binding, boolean pressed);
}
