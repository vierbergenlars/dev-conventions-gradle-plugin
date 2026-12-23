package be.vbgn.gradle.devconventions.conventions.impl

import be.vbgn.gradle.devconventions.conventions.Convention
import org.gradle.api.Project

class SonarqubeCiDetectConvention implements Convention {
    @Override
    void apply(Project project) {
        project.plugins.withId("org.sonarqube") {
            project.plugins.withId("be.vbgn.ci-detect") {
                if (project.ci.isCi()) {
                    project.sonarqube {
                        properties {
                            if (project.ci.isPullRequest()) {
                                property "sonar.pullrequest.branch", project.ci.getBranch()
                                property "sonar.pullrequest.key", project.ci.getPullRequest()
                                property "sonar.pullrequest.base", project.ci.getPullRequestTargetBranch()
                            } else {
                                property "sonar.branch.name", project.ci.getBranch()
                            }
                        }
                    }
                }
            }
        }
    }
}
