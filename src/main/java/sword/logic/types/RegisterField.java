package sword.logic.types;

import static sword.logic.compiler.PreconditionUtils.ensureNonNull;

public final class RegisterField {
    private final String mName;
    private final Type mType;

    public RegisterField(String name, Type type) {
        ensureNonNull(name, type);
        mName = name;
        mType = type;
    }

    public String getName() {
        return mName;
    }

    public Type getType() {
        return mType;
    }

    @Override
    public int hashCode() {
        return mName.hashCode();
    }

    @Override
    public boolean equals(Object obj) {
        return this == obj || obj instanceof RegisterField that &&
                mName.equals(that.mName) &&
                mType.equals(that.mType);
    }
}
