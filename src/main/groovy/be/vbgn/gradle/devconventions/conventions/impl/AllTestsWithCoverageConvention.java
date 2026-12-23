package be.vbgn.gradle.devconventions.conventions.impl;

import be.vbgn.gradle.devconventions.conventions.Convention;
import org.gradle.api.Project;
import org.gradle.api.plugins.JavaBasePlugin;
import org.gradle.api.tasks.SourceSet;
import org.gradle.api.tasks.SourceSetContainer;
import org.gradle.api.tasks.TaskCollection;
import org.gradle.api.tasks.testing.Test;
import org.gradle.language.base.plugins.LifecycleBasePlugin;
import org.gradle.testing.jacoco.tasks.JacocoCoverageVerification;
import org.gradle.testing.jacoco.tasks.JacocoReport;
import org.gradle.testing.jacoco.tasks.JacocoReportBase;

public class AllTestsWithCoverageConvention implements Convention {

    @Override
    public void apply(Project project) {
        project.getPlugins().withId("jacoco", plugin -> {
            TaskCollection<Test> testTasks = project.getTasks().withType(Test.class);

            testTasks.all(testTask -> {
                // Do not configure test task with jacoco, as that is already done by the jacoco plugin itself
                if (project.getPlugins().hasPlugin(JavaBasePlugin.class) && testTask.getName().equals("test")) {
                    return;
                }

                String taskName = toUpperCamelCase(testTask.getName());
                project.getTasks().register("jacoco" + taskName + "Report", JacocoReport.class,
                        jacocoReport -> configureJacoco(project, testTask, jacocoReport));
                project.getTasks().register("jacoco" + taskName + "CoverageVerification", JacocoCoverageVerification.class,
                        coverageVerification -> configureJacoco(project, testTask, coverageVerification));
            });
        });
    }

    private SourceSet findMainSourceSet(Project project) {
        SourceSetContainer sourceSets = project.getExtensions().findByType(SourceSetContainer.class);
        if (sourceSets == null) {
            return null;
        }
        return sourceSets.findByName("main");
    }

    private void configureJacoco(Project project, Test testTask, JacocoReportBase jacoco) {
        jacoco.setGroup(LifecycleBasePlugin.VERIFICATION_GROUP);
        jacoco.dependsOn(testTask);
        jacoco.executionData(testTask);
        SourceSet mainSourceSet = findMainSourceSet(project);
        if (mainSourceSet != null) {
            jacoco.sourceSets(mainSourceSet);
        }
    }

    private static String toUpperCamelCase(String input) {
        if (input == null || input.isEmpty()) {
            return "";
        }
        StringBuilder result = new StringBuilder(input.length());
        boolean capitalizeNext = true;
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (Character.isLetterOrDigit(c)) {
                result.append(capitalizeNext ? Character.toUpperCase(c) : c);
                capitalizeNext = false;
            } else {
                capitalizeNext = true;
            }
        }
        return result.toString();
    }
}
