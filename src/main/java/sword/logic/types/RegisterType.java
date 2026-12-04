package sword.logic.types;

import sword.collections.ImmutableHashMap;
import sword.collections.ImmutableHashSet;
import sword.collections.ImmutableMap;
import sword.collections.ImmutableSet;

import static sword.logic.compiler.PreconditionUtils.ensureNonNull;
import static sword.logic.compiler.PreconditionUtils.ensureValidArguments;

public final class RegisterType implements Type {
    private final Definition mDefinition;
    private final ImmutableMap<String, Type> mRestrictedFields;

    public RegisterType(Definition definition, ImmutableMap<String, Type> restrictedFields) {
        ensureNonNull(definition);
        ensureValidArguments(restrictedFields.keySet().size() == restrictedFields.size() &&
                restrictedFields.keySet().allMatch(key -> {
                    final Type defType = definition.mFields.get(key);
                    final Type restrictedType = restrictedFields.get(key);
                    return !defType.equals(restrictedType) && defType.canFit(restrictedType);
                }));
        mDefinition = definition;
        mRestrictedFields = restrictedFields;
    }

    public Definition getDefinition() {
        return mDefinition;
    }

    public ImmutableMap<String, Type> getFields() {
        return mDefinition.mFields.putAll(mRestrictedFields);
    }

    private interface Operation {
        Type apply(Type a, Type b);
    }

    private Type performOperation(RegisterType that, Operation operation) {
        final ImmutableMap<String, Type> thisFields = getFields();
        final ImmutableMap<String, Type> thatFields = that.getFields();
        final ImmutableHashMap.Builder<String, Type> builder = new ImmutableHashMap.Builder<>();
        for (String fieldName : thisFields.keySet()) {
            final Type thisFieldType = thisFields.get(fieldName);
            final Type thatFieldType = thatFields.get(fieldName);

            final Type newType = operation.apply(thisFieldType, thatFieldType);
            if (newType == null) {
                return null;
            }
            else if (!newType.equals(mDefinition.mFields.get(fieldName))) {
                builder.put(fieldName, newType);
            }
        }

        final ImmutableMap<String, Type> newRestrictedFields = builder.build();
        return newRestrictedFields.equalMap(mRestrictedFields)? this :
                newRestrictedFields.equalMap(that.mRestrictedFields)? that :
                        new RegisterType(mDefinition, newRestrictedFields);
    }

    @Override
    public Type getUnion(Type other) {
        if (other instanceof RegisterType that) {
            return (mDefinition == that.mDefinition)? performOperation(that, Type::getUnion) :
                    new RegisterUnionType(new ImmutableHashSet.Builder<RegisterType>()
                        .add(this)
                        .add(that)
                        .build());
        }
        else if (other instanceof RegisterUnionType that) {
            final ImmutableSet<RegisterType> thatRegs = that.getRegisters();
            final int index = thatRegs.indexWhere(r -> r.getDefinition() == mDefinition);
            if (index >= 0) {
                final RegisterType oldReg = thatRegs.valueAt(index);
                final RegisterType newReg = (RegisterType) getUnion(oldReg);
                return (oldReg == newReg)? that : new RegisterUnionType(thatRegs.removeAt(index).add(newReg));
            }
            else {
                return new RegisterUnionType(thatRegs.add(this));
            }
        }
        else {
            return null;
        }
    }

    @Override
    public Type getIntersection(Type other) {
        return (other instanceof RegisterType that && mDefinition == that.mDefinition)?
                performOperation(that, Type::getIntersection) : null;
    }

    @Override
    public int hashCode() {
        return mRestrictedFields.size();
    }

    @Override
    public boolean equals(Object obj) {
        return this == obj || obj instanceof RegisterType that &&
                mDefinition == that.mDefinition &&
                mRestrictedFields.equalMap(that.mRestrictedFields);
    }

    /**
     * Allow to distinguish among registers with the same field names.
     * <p>
     * 2 Registers will be considered to be the same type if both register type points to the same definition instance.
     */
    public static final class Definition {
        private final ImmutableMap<String, Type> mFields;

        public Definition(ImmutableMap<String, Type> fields) {
            ensureValidArguments(!fields.isEmpty() && fields.keySet().size() == fields.size());
            mFields = fields;
        }

        public ImmutableMap<String, Type> getFields() {
            return mFields;
        }
    }
}
