package com.craisinlord.anthology.legs;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;

public record LegRig(List<LegDefinition> legs, float maxPitch, float maxRoll, float tiltSmoothing, double probeUp, double probeDown) {
    public LegRig {
        legs = List.copyOf(legs);
        maxPitch = Mth.clamp(maxPitch, 0.0F, 89.0F);
        maxRoll = Mth.clamp(maxRoll, 0.0F, 89.0F);
        tiltSmoothing = Mth.clamp(tiltSmoothing, 0.0F, 1.0F);
        probeUp = Math.max(0.0D, probeUp);
        probeDown = Math.max(0.0D, probeDown);
    }

    public LegDefinition leg(int index) {
        return this.legs.get(index);
    }

    public int size() {
        return this.legs.size();
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private final List<LegDefinition> legs = new ArrayList<>();
        private float maxPitch = 20.0F;
        private float maxRoll = 20.0F;
        private float tiltSmoothing = 0.25F;
        private double probeUp = 1.5D;
        private double probeDown = 3.0D;

        private Builder() {
        }

        public Builder leg(LegDefinition leg) {
            this.legs.add(leg);
            return this;
        }

        public Builder tilt(float maxPitch, float maxRoll, float smoothing) {
            this.maxPitch = maxPitch;
            this.maxRoll = maxRoll;
            this.tiltSmoothing = smoothing;
            return this;
        }

        public Builder probe(double up, double down) {
            this.probeUp = up;
            this.probeDown = down;
            return this;
        }

        public LegRig build() {
            return new LegRig(this.legs, this.maxPitch, this.maxRoll, this.tiltSmoothing, this.probeUp, this.probeDown);
        }
    }
}
