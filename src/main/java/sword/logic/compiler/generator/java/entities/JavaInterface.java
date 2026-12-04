package sword.logic.compiler.generator.java.entities;

import sword.collections.ImmutableList;
import sword.collections.MutableList;
import sword.logic.compiler.generator.java.types.JavaType;

import java.util.Objects;

import static sword.logic.compiler.PreconditionUtils.ensureNonNull;
import static sword.logic.compiler.PreconditionUtils.ensureValidArguments;
import static sword.logic.compiler.PreconditionUtils.ensureValidState;

public final class JavaInterface implements JavaClass {
    public static final class Modifiers {
        public static final int PUBLIC = 1;

        private Modifiers() {
        }
    }

    private final JavaClassReference mReference;
    private final ImmutableList<String> mGenericTypeNames;
    private final ImmutableList<JavaInterface> mExtendingInterfaces;
    private final int mModifiers;

    private final MutableList<JavaMethodReference> mAddedMethods = MutableList.empty();

    JavaInterface(
            JavaClassReference reference,
            ImmutableList<String> genericTypeNames,
            ImmutableList<JavaInterface> extendingInterfaces,
            int modifiers) {
        ensureNonNull(reference, genericTypeNames, extendingInterfaces);
        ensureValidArguments(genericTypeNames.allMatch(a -> a.length() > 0) && genericTypeNames.toSet().size() == genericTypeNames.size());
        ensureValidState(extendingInterfaces.toSet().size() == extendingInterfaces.size() && extendingInterfaces.allMatch(Objects::nonNull));
        mReference = reference;
        mGenericTypeNames = genericTypeNames;
        mExtendingInterfaces = extendingInterfaces;
        mModifiers = modifiers;
    }

    @Override
    public JavaClassReference getReference() {
        return mReference;
    }

    public ImmutableList<String> getGenericTypeNames() {
        return mGenericTypeNames;
    }

    public ImmutableList<JavaInterface> getExtendingInterfaces() {
        return mExtendingInterfaces;
    }

    @Override
    public JavaPackage getPackage() {
        return mReference.getPackage();
    }

    @Override
    public String getName() {
        return mReference.getName();
    }

    public boolean isPublic() {
        return (mModifiers & Modifiers.PUBLIC) != 0;
    }

    public ImmutableList<JavaMethodReference> getMethods() {
        return mAddedMethods.toImmutable();
    }

    public JavaMethodReference addMethodReference(String methodName, ImmutableList<JavaType> parameters, JavaType returnType) {
        final JavaMethodReference newRef = new JavaMethodReference(this, methodName, parameters, returnType);
        mAddedMethods.append(newRef);
        return newRef;
    }

    @Override
    public int hashCode() {
        return mReference.hashCode();
    }

    @Override
    public boolean equals(Object obj) {
        return this == obj || obj instanceof JavaInterface that &&
                mReference.equals(that.mReference) &&
                mExtendingInterfaces.equals(that.mExtendingInterfaces) &&
                mModifiers == that.mModifiers;
    }
}
