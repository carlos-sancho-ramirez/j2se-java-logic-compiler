package sword.logic.compiler.generator.java.entities;

import sword.logic.compiler.generator.java.expressions.JavaExpression;
import sword.logic.compiler.generator.java.types.JavaType;

import java.util.Objects;

import static sword.logic.compiler.PreconditionUtils.ensureNonNull;

public final class JavaField {
    public static final class Modifiers {
        public static final int PUBLIC = 1;
        public static final int PROTECTED = 2;
        public static final int PRIVATE = 4;
        public static final int STATIC = 8;
        public static final int FINAL = 16;

        private Modifiers() {
        }
    }

    private final JavaFieldReference mReference;
    private final int mModifiers;
    private final JavaExpression mInitialValueExpression;

    JavaField(JavaFieldReference reference, int modifiers, JavaExpression initialValueExpression) {
        ensureNonNull(reference);
        mReference = reference;
        mModifiers = modifiers;
        mInitialValueExpression = initialValueExpression;
    }

    public String getName() {
        return mReference.getName();
    }

    public JavaType getType() {
        return mReference.getType();
    }

    public boolean isPublic() {
        return (mModifiers & Modifiers.PUBLIC) != 0;
    }

    public boolean isProtected() {
        return (mModifiers & Modifiers.PROTECTED) != 0;
    }

    public boolean isPrivate() {
        return (mModifiers & Modifiers.PRIVATE) != 0;
    }

    public boolean isStatic() {
        return (mModifiers & Modifiers.STATIC) != 0;
    }

    public boolean isFinal() {
        return (mModifiers & Modifiers.FINAL) != 0;
    }

    public JavaExpression getInitialValueExpression() {
        return mInitialValueExpression;
    }

    @Override
    public int hashCode() {
        return mReference.hashCode();
    }

    @Override
    public boolean equals(Object obj) {
        return this == obj || obj instanceof JavaField that &&
                mReference.equals(that.mReference) &&
                mModifiers == that.mModifiers &&
                Objects.equals(mInitialValueExpression, that.mInitialValueExpression);
    }
}
