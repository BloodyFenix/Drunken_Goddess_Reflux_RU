package com.winlator.cmod.inputcontrols;

public abstract class ControlElement {
    public abstract boolean containsPoint(float x, float y);
    public abstract boolean handleTouchDown(int id, float x, float y);
    public abstract boolean handleTouchMove(int id, float x, float y);
    public abstract boolean handleTouchUp(int id);
}
