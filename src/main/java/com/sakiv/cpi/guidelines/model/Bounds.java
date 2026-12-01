package com.sakiv.cpi.guidelines.model;

/** Diagram bounds of a BPMN shape (from bpmndi:BPMNShape/dc:Bounds). */
public record Bounds(double x, double y, double width, double height) {
    public double centerX() { return x + width / 2; }
    public double centerY() { return y + height / 2; }
    public double right() { return x + width; }
    public double bottom() { return y + height; }

    public boolean overlaps(Bounds o) {
        return x < o.right() && o.x < right() && y < o.bottom() && o.y < bottom();
    }
}
