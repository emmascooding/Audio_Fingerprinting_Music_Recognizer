pipeline {
    agent any

    tools {
        maven 'maven-3.9'
        jdk 'jdk-21'
    }

    options {
        timestamps()
        timeout(time: 30, unit: 'MINUTES')
        buildDiscarder(logRotator(numToKeepStr: '15'))
    }

    environment {
        CI_DB_CONTAINER = "pg-ci-${env.BUILD_NUMBER}"
        CI_DB_NAME      = 'audio_ci'
        CI_DB_USER      = 'ci'
        CI_DB_PASSWORD  = 'ci'
        TESTCONTAINERS_HOST_OVERRIDE = 'host.docker.internal'
        DOCKER_HOST = 'unix:///var/run/docker.sock'
    }
    triggers {
        pollSCM('H/5 * * * *')
    }

    stages {
        stage('Build') {
            steps {
                sh 'mvn -B -q clean compile'
            }
        }

        stage('Unit tests') {
            steps {
                // surefire runs *Test classes. Tests that need Docker are named *IT and run below.
                sh 'mvn -B test'
            }
        }

        stage('Quality') {
            steps {
                // coverage report; add Checkstyle/SpotBugs here if you use them
                sh 'mvn -B -q org.jacoco:jacoco-maven-plugin:0.8.12:prepare-agent test org.jacoco:jacoco-maven-plugin:0.8.12:report'
            }
        }

        stage('Start CI database') {
            steps {
                sh '''
                    docker rm -f "$CI_DB_CONTAINER" >/dev/null 2>&1 || true
                    docker run -d --name "$CI_DB_CONTAINER" \
                        -e POSTGRES_USER="$CI_DB_USER" -e POSTGRES_PASSWORD="$CI_DB_PASSWORD" -e POSTGRES_DB="$CI_DB_NAME" \
                        postgres:16 >/dev/null
                    # The image prints "ready to accept connections" twice: after init, and after its restart.
                    for i in $(seq 1 40); do
                        n=$(docker logs "$CI_DB_CONTAINER" 2>&1 | grep -c "ready to accept connections" || true)
                        [ "$n" -ge 2 ] && exit 0
                        sleep 2
                    done
                    echo "Postgres did not become ready"; docker logs "$CI_DB_CONTAINER"; exit 1
                '''
                script {
                    // Jenkins and the database container are both on Docker's default bridge: reach it by IP.
                    env.CI_DB_HOST = sh(returnStdout: true, script:
                        "docker inspect -f '{{range .NetworkSettings.Networks}}{{.IPAddress}}{{end}}' $CI_DB_CONTAINER").trim()
                }
            }
        }

        stage('Integration tests') {
            steps {
                // Liquibase update + rollback check against the CI database
                withEnv(["TEST_DB_URL=jdbc:postgresql://${env.CI_DB_HOST}:5432/${env.CI_DB_NAME}",
                         "TEST_DB_USER=${env.CI_DB_USER}", "TEST_DB_PASSWORD=${env.CI_DB_PASSWORD}"]) {
                    sh 'mvn -B -q test-compile failsafe:integration-test failsafe:verify -Dit.test=SchemaMigrationIT'
                }
            }
        }

        stage('Recognition check') {
            steps {
                // Indexes the test tracks (20 synthetic songs, or the real ones in src/test/resources/songs)
                // and verifies that clean and noisy clips are recognised. A wrong answer fails the build.
                withEnv(["TEST_DB_URL=jdbc:postgresql://${env.CI_DB_HOST}:5432/${env.CI_DB_NAME}",
                         "TEST_DB_USER=${env.CI_DB_USER}", "TEST_DB_PASSWORD=${env.CI_DB_PASSWORD}"]) {
                    sh 'mvn -B -q test-compile failsafe:integration-test failsafe:verify -Dit.test=RecognitionAcceptanceIT'
                }
            }
        }

        stage('Package') {
            steps {
                sh 'mvn -B -q package -DskipTests'
                archiveArtifacts artifacts: 'target/*.jar', fingerprint: true, onlyIfSuccessful: true

            }
        }
        stage('Deploy') {
            when {
                anyOf {
                    branch 'main'
                    buildingTag()
                }
            }
            steps {
                withCredentials([string(credentialsId: 'github-token-secret', variable: 'GH_TOKEN')]) {                    sh '''
                        JAR=$(ls target/*.jar | grep -v original | head -n 1)
                        if [ -n "$TAG_NAME" ]; then
                            # Tagged version: a normal release with the installer attached
                            gh release create "$TAG_NAME" "$JAR" --repo emmascooding/Audio_Fingerprinting_Music_Recognizer \
                                --title "$TAG_NAME" --generate-notes
                        else
                            # main: replace the rolling "latest" pre-release
                            gh release delete latest --repo emmascooding/Audio_Fingerprinting_Music_Recognizer --cleanup-tag --yes || true
                            gh release create latest "$JAR" --repo emmascooding/Audio_Fingerprinting_Music_Recognizer --prerelease \
                                --target "$GIT_COMMIT" --title "Latest build $BUILD_NUMBER" \
                                --notes "Automatic build of main (commit $GIT_COMMIT)"
                        fi
                    '''
                }
            }
        }
    }


    post {
        always {
            junit allowEmptyResults: true, testResults: 'target/surefire-reports/*.xml, target/failsafe-reports/*.xml'
            sh 'docker rm -f "$CI_DB_CONTAINER" >/dev/null 2>&1 || true'
        }
    }
}
