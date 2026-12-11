package sword.logic.compiler.generator.java;

import sword.collections.ImmutableHashSet;
import sword.collections.ImmutableList;
import sword.collections.ImmutableSet;
import sword.logic.compiler.generator.Formatter;
import sword.logic.compiler.generator.java.entities.JavaClass;
import sword.logic.compiler.generator.java.entities.JavaConstructor;
import sword.logic.compiler.generator.java.entities.JavaEnum;
import sword.logic.compiler.generator.java.entities.JavaField;
import sword.logic.compiler.generator.java.entities.JavaImportableReference;
import sword.logic.compiler.generator.java.entities.JavaInterface;
import sword.logic.compiler.generator.java.entities.JavaMethod;
import sword.logic.compiler.generator.java.entities.JavaMethodReference;
import sword.logic.compiler.generator.java.entities.JavaNormalClass;
import sword.logic.compiler.generator.java.entities.JavaPackage;
import sword.logic.compiler.generator.java.statements.JavaStatement;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.PrintWriter;

public final class JavaCodeWriter {
    private void writeInterfaceSource(PrintWriter out, JavaInterface javaClass) {
        final StringBuilder classSignature = new StringBuilder();
        if (javaClass.isPublic()) {
            classSignature.append("public ");
        }

        classSignature.append("interface ").append(javaClass.getName());

        if (!javaClass.getGenericTypeNames().isEmpty()) {
            classSignature
                    .append("<")
                    .append(javaClass.getGenericTypeNames().reduce((a, b) -> a + ", " + b))
                    .append(">");
        }

        if (!javaClass.getExtendingInterfaces().isEmpty()) {
            classSignature.append(" extends ").append(javaClass.getExtendingInterfaces()
                    .map(JavaInterface::getName)
                    .reduce((a, b) -> a + ", " + b));
        }

        classSignature.append(" {");
        out.println(classSignature);

        final Formatter classFormatter = new JavaDefaultFormatter().increaseIndentation();
        final ImmutableSet<JavaImportableReference> importedClassReferences = new ImmutableHashSet.Builder<JavaImportableReference>()
                .add(JavaPackage.createPackage("java").newSubpackage("lang").newWildcardReference())
                .add(javaClass.getPackage().newWildcardReference())
                .build();

        for (JavaMethodReference method : javaClass.getMethods()) {
            final StringBuilder methodSignature = new StringBuilder(classFormatter.getIndentation());
            out.println(methodSignature
                    .append(method.getReturnType().getTypeText(importedClassReferences))
                    .append(" ")
                    .append(method.getName())
                    .append("(")
                    .append(method.getParameters().indexes()
                            .map(index -> method.getParameters().valueAt(index).getTypeText(importedClassReferences) + " param" + (index + 1))
                            .reduce((a, b) -> a + ", " + b, ""))
                    .append(");"));
        }

        out.println("}");
    }

    private boolean isMethodImplementation(JavaMethodReference methodRef, ImmutableList<JavaInterface> implementingInterfaces) {
        // This is currently checking if method names and parameters, but return types are ignored
        // TODO: Check return types to determine if this method is an implementation or not
        return implementingInterfaces.anyMatch(interf -> interf.getMethods().anyMatch(interfMethod -> methodRef.getName().equals(interfMethod.getName()) && methodRef.getParameters().equals(interfMethod.getParameters())) ||
                isMethodImplementation(methodRef, interf.getExtendingInterfaces()));
    }

    private void writeNormalClassSource(PrintWriter out, JavaNormalClass javaClass) {
        final StringBuilder classSignature = new StringBuilder();
        if (javaClass.isPublic()) {
            classSignature.append("public ");
        }

        if (javaClass.isFinal()) {
            classSignature.append("final ");
        }

        classSignature.append("class ")
                .append(javaClass.getName());

        if (!javaClass.getImplementingInterfaces().isEmpty()) {
            classSignature.append(" implements ").append(javaClass.getImplementingInterfaces()
                    .map(JavaInterface::getName)
                    .reduce((a, b) -> a + ", " + b));
        }

        classSignature.append(" {");
        out.println(classSignature);

        final Formatter classFormatter = new JavaDefaultFormatter().increaseIndentation();
        final ImmutableSet<JavaImportableReference> importedClassReferences = new ImmutableHashSet.Builder<JavaImportableReference>()
                .add(JavaPackage.createPackage("java").newSubpackage("lang").newWildcardReference())
                .add(javaClass.getPackage().newWildcardReference())
                .build();

        for (JavaField field : javaClass.getFields()) {
            final StringBuilder fieldSignature = new StringBuilder(classFormatter.getIndentation());
            if (field.isPublic()) {
                fieldSignature.append("public ");
            }
            else if (field.isProtected()) {
                fieldSignature.append("protected ");
            }
            else if (field.isPrivate()) {
                fieldSignature.append("private ");
            }

            if (field.isStatic()) {
                fieldSignature.append("static ");
            }

            if (field.isFinal()) {
                fieldSignature.append("final ");
            }

            fieldSignature
                    .append(field.getType().getTypeText(importedClassReferences))
                    .append(" ")
                    .append(field.getName());

            if (field.getInitialValueExpression() != null) {
                fieldSignature.append(" = ")
                        .append(field.getInitialValueExpression().getText(importedClassReferences, classFormatter));
            }

            out.println(fieldSignature.append(";"));
        }

        for (JavaConstructor constructor : javaClass.getConstructors()) {
            final StringBuilder constructorSignature = new StringBuilder(classFormatter.getIndentation());
            if (constructor.isPublic()) {
                constructorSignature.append("public ");
            }
            else if (constructor.isProtected()) {
                constructorSignature.append("protected ");
            }
            else if (constructor.isPrivate()) {
                constructorSignature.append("private ");
            }

            out.println();
            out.println(constructorSignature
                    .append(javaClass.getName())
                    .append("(")
                    .append(constructor.getParameters()
                            .map(param -> param.getType().getTypeText(importedClassReferences) + " " + param.getName())
                            .reduce((a, b) -> a + ", " + b, ""))
                    .append(") {"));

            final Formatter methodFormatter = classFormatter.increaseIndentation();
            for (JavaStatement statement : constructor.getStatements()) {
                out.println(statement.getText(importedClassReferences, methodFormatter));
            }

            out.println(classFormatter.getIndentation() + "}");
        }

        for (JavaMethod method : javaClass.getMethods()) {
            out.println();
            if (isMethodImplementation(method.getReference(), javaClass.getImplementingInterfaces())) {
                out.println(classFormatter.getIndentation() + "@Override");
            }

            final StringBuilder methodSignature = new StringBuilder(classFormatter.getIndentation());
            if (method.isPublic()) {
                methodSignature.append("public ");
            }
            else if (method.isProtected()) {
                methodSignature.append("protected ");
            }
            else if (method.isPrivate()) {
                methodSignature.append("private ");
            }

            if (method.isStatic()) {
                methodSignature.append("static ");
            }

            if (method.isFinal()) {
                methodSignature.append("final ");
            }

            out.println(methodSignature
                    .append(method.getReturnType().getTypeText(importedClassReferences))
                    .append(" ")
                    .append(method.getName())
                    .append("(")
                    .append(method.getParameters()
                            .map(param -> param.getType().getTypeText(importedClassReferences) + " " + param.getName())
                            .reduce((a, b) -> a + ", " + b, ""))
                    .append(") {"));

            final Formatter methodFormatter = classFormatter.increaseIndentation();
            for (JavaStatement statement : method.getStatements()) {
                out.println(statement.getText(importedClassReferences, methodFormatter));
            }

            out.println(classFormatter.getIndentation() + "}");
        }

        out.println("}");
    }

    private void writeEnumClassSource(PrintWriter out, JavaEnum javaClass) {
        final StringBuilder classSignature = new StringBuilder();
        if (javaClass.isPublic()) {
            classSignature.append("public ");
        }

        out.println(classSignature.append("enum ").append(javaClass.getName()).append(" {"));
        final Formatter classFormatter = new JavaDefaultFormatter().increaseIndentation();
        out.println(javaClass.getValues()
                .map(v -> classFormatter.getIndentation() + v.getName())
                .reduce((a, b) -> a + ",\n" + b, ""));
        out.println("}");
    }

    public void writeSource(String outputDir, JavaClass javaClass) {
        final JavaPackage javaPackage = javaClass.getPackage();
        final ImmutableList<String> packageStringList = javaPackage.toStringList();
        File directory = new File(outputDir);
        if (directory.exists()) {
            for (String subfolder : packageStringList) {
                directory = new File(directory, subfolder);
                if (!directory.exists() && !directory.mkdir()) {
                    throw new RuntimeException("Unable to create directory " + directory);
                }
            }
        }

        final String path = outputDir + File.separator + packageStringList.map(s -> s + File.separator).reduce((a, b) -> a + b, "") + javaClass.getName() + ".java";
        try (FileOutputStream outStream = new FileOutputStream(path)) {
            final PrintWriter out = new PrintWriter(outStream, true);
            out.println("package " + packageStringList.reduce((a, b) -> a + "." + b) + ";");
            out.println();
            if (javaClass instanceof JavaInterface cls) {
                writeInterfaceSource(out, cls);
            }
            else if (javaClass instanceof JavaNormalClass cls) {
                writeNormalClassSource(out, cls);
            }
            else {
                final JavaEnum cls = (JavaEnum) javaClass;
                writeEnumClassSource(out, cls);
            }
        }
        catch (IOException e) {
            throw new RuntimeException(e);
        }
    }
}
