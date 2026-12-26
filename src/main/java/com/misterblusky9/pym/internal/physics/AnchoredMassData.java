package com.misterblusky9.pym.internal.physics;

import dev.ryanhcode.sable.api.physics.mass.MassData;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3d;
import org.joml.Matrix3dc;
import org.joml.Vector3dc;

public final class AnchoredMassData implements MassData {
    private final MassData delegate;

    public AnchoredMassData(MassData delegate) {
        this.delegate = delegate;
    }

    @Override
    public double getMass() {
        return 0.0D;
    }

    @Override
    public double getInverseMass() {
        return 0.0D;
    }

    @Override
    public Matrix3dc getInertiaTensor() {
        return new Matrix3d().zero();
    }

    @Override
    public Matrix3dc getInverseInertiaTensor() {
        return new Matrix3d().zero();
    }

    @Override
    public @Nullable Vector3dc getCenterOfMass() {
        return this.delegate.getCenterOfMass();
    }

    @Override
    public double getInverseNormalMass(Vector3dc position, Vector3dc direction) {
        return 0.0D;
    }
}
