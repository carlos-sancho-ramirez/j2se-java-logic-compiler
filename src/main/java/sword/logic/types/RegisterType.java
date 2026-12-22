package sword.logic.types;

import sword.collections.ImmutableHashMap;
import sword.collections.ImmutableHashSet;
import sword.collections.ImmutableList;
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
                    final Type defType = definition.getFields().get(key);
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
        return mDefinition.getFields().putAll(mRestrictedFields);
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
            else if (!newType.equals(mDefinition.getFields().get(fieldName))) {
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
        if (other instanceof RegisterType that && mDefinition == that.mDefinition) {
            return performOperation(that, Type::getIntersection);
        }
        else if (other instanceof RegisterUnionType that) {
            final int index = that.getRegisters().indexWhere(r -> r.getDefinition() == mDefinition);
            return (index < 0)? null : getIntersection(that.getRegisters().valueAt(index));
        }
        else {
            return null;
        }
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
        private final ImmutableList<RegisterField> mFields;
        private ImmutableList<String> mFieldNames;
        private ImmutableMap<String, Type> mFieldMap;

        public Definition(ImmutableList<RegisterField> fields) {
            ensureValidArguments(!fields.isEmpty() && fields.map(RegisterField::getName).toSet().size() == fields.size());
            mFields = fields;
        }

        /**
         * Return a list of all fields declared for this register in the same order they have been declared in the source code.
         * <p>
         * Note that this list will contain at least one element, so it will never be null.
         * Also note that, even if this is a list to ensure a proper order, none of the names is repeated within the list.
         *
         * @return The list of all field names for this register in the same order they have been declared in the source code.
         */
        public ImmutableList<String> getFieldNames() {
            if (mFieldNames == null) {
                mFieldNames = mFields.map(RegisterField::getName);
            }

            return mFieldNames;
        }

        /**
         * Return a map containing the type of each field according to its name.
         * <p>
         * This is intentionally a map, instead of a list, in order to make searches on it faster.
         * Note that the order of the names within this map may NOT be the order in which fields have been declared in the source file.
         *
         * @return A map matching each field name with its corresponding type, as declared in the source code.
         */
        public ImmutableMap<String, Type> getFields() {
            if (mFieldMap == null) {
                mFieldMap = getFieldNames()
                        .toSet()
                        .assign(name -> mFields.findFirst(f -> f.getName().equals(name), null).getType());
            }

            return mFieldMap;
        }
    }
}
