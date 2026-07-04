package cn.vanillaaa.xcore.core;

public class DynamicEffect {
    private String effectId;
    private int duration;
    private int amplifier;
    private boolean onConsume;
    private boolean onStep;

    public DynamicEffect() {}

    public DynamicEffect(String effectId, int duration, int amplifier, boolean onConsume, boolean onStep) {
        this.effectId = effectId;
        this.duration = duration;
        this.amplifier = amplifier;
        this.onConsume = onConsume;
        this.onStep = onStep;
    }

    public String getEffectId() { return effectId; }
    public void setEffectId(String effectId) { this.effectId = effectId; }
    public int getDuration() { return duration; }
    public void setDuration(int duration) { this.duration = duration; }
    public int getAmplifier() { return amplifier; }
    public void setAmplifier(int amplifier) { this.amplifier = amplifier; }
    public boolean isOnConsume() { return onConsume; }
    public void setOnConsume(boolean onConsume) { this.onConsume = onConsume; }
    public boolean isOnStep() { return onStep; }
    public void setOnStep(boolean onStep) { this.onStep = onStep; }
}
