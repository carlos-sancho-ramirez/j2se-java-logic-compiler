package sword.logic.compiler.generator.java.entities;

import sword.logic.compiler.generator.java.expressions.JavaExpression;
import sword.logic.compiler.generator.java.types.JavaType;

import static sword.logic.compiler.PreconditionUtils.ensureNonNull;

public final class JavaFieldReference {
    private final JavaNormalClass mClass;
    private final JavaVariable mVariable;

    JavaFieldReference(JavaNormalClass javaClass, JavaVariable variable) {
        ensureNonNull(javaClass, variable);
        mClass = javaClass;
        mVariable = variable;
    }

    public String getName() {
        return mVariable.getName();
    }

    public JavaType getType() {
        return mVariable.getType();
    }

    public JavaField newField(int modifiers, JavaExpression initialValueExpression) {
        return new JavaField(this, modifiers, initialValueExpression);
    }

    @Override
    public int hashCode() {
        return mVariable.hashCode();
    }

    @Override
    public boolean equals(Object obj) {
        return this == obj || obj instanceof JavaFieldReference that &&
                mClass.equals(that.mClass) &&
                mVariable.equals(that.mVariable);
    }
}
