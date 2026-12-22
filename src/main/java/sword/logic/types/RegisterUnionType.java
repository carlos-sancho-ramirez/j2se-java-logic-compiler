package sword.logic.types;

import sword.collections.ImmutableSet;

import java.util.Objects;

import static sword.logic.compiler.PreconditionUtils.ensureValidArguments;

public final class RegisterUnionType implements Type {
    private final ImmutableSet<RegisterType> mRegisters;

    public RegisterUnionType(ImmutableSet<RegisterType> registers) {
        ensureValidArguments(registers.size() >= 2);
        mRegisters = registers;
    }

    public ImmutableSet<RegisterType> getRegisters() {
        return mRegisters;
    }

    @Override
    public Type getIntersection(Type other) {
        if (other instanceof RegisterType that) {
            final int index = mRegisters.indexWhere(reg -> reg.getDefinition() == that.getDefinition());
            return (index >= 0)? mRegisters.valueAt(index).getIntersection(that) : null;
        }
        else if (other instanceof RegisterUnionType that) {
            final ImmutableSet<RegisterType> intersected = mRegisters.map(reg -> {
                final int index = that.getRegisters().indexWhere(r -> reg.getDefinition() == r.getDefinition());
                return (index < 0)? null : (RegisterType) reg.getIntersection(that.getRegisters().valueAt(index));
            }).filter(Objects::nonNull).toSet();

            if (intersected.isEmpty()) {
                return null;
            }
            else if (intersected.size() == 1) {
                return intersected.valueAt(0);
            }
            else {
                final RegisterUnionType result = new RegisterUnionType(intersected);
                return equals(result)? this : result;
            }
        }
        else {
            return null;
        }
    }

    @Override
    public Type getUnion(Type other) {
        if (other instanceof RegisterType that) {
            final int index = mRegisters.indexWhere(reg -> reg.getDefinition() == that.getDefinition());
            if (index >= 0) {
                final RegisterType oldReg = mRegisters.valueAt(index);
                final RegisterType newReg = (RegisterType) oldReg.getUnion(that);
                return (oldReg == newReg)? this : new RegisterUnionType(mRegisters.removeAt(index).add(newReg));
            }
            else {
                return new RegisterUnionType(mRegisters.add(that));
            }
        }
        else if (other instanceof RegisterUnionType that) {
            ImmutableSet<RegisterType> newRegs = mRegisters;
            for (RegisterType reg : that.getRegisters()) {
                final int index = newRegs.indexWhere(r -> r.getDefinition() == reg.getDefinition());
                if (index >= 0) {
                    final RegisterType oldReg = newRegs.valueAt(index);
                    final RegisterType newReg = (RegisterType) oldReg.getUnion(reg);
                    if (oldReg != newReg) {
                        newRegs = newRegs.removeAt(index).add(newReg);
                    }
                }
                else {
                    newRegs = newRegs.add(reg);
                }
            }

            return (mRegisters == newRegs)? this : new RegisterUnionType(newRegs);
        }
        else {
            return null;
        }
    }

    public int hashCode() {
        return mRegisters.map(RegisterType::hashCode).reduce(Integer::sum);
    }

    @Override
    public boolean equals(Object obj) {
        return this == obj || obj instanceof RegisterUnionType that &&
                mRegisters.equalSet(that.mRegisters);
    }
}
