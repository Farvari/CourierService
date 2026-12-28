pipeline {
    agent any
    options {
        skipDefaultCheckout()
    }
    tools {
        maven 'Maven-3'
    }
    parameters {
        choice(
            name: 'ENVIRONMENT',
            choices: ['dev', 'test'],
            description: 'Environment configuration to deploy and verify'
        )
    }
    environment {
        DEPLOY_DIR = 'C:\\JenkinsDeploy\\DeliveryService'
    }
    stages {
        stage('Checkout') {
            steps {
                checkout scm
            }
        }
        stage('Build') {
            steps {
                bat 'mvn -B compile'
            }
        }
        stage('Static Analysis') {
            steps {
                bat 'mvn -B checkstyle:check'
            }
        }
        stage('Test') {
            steps {
                bat 'mvn -B test -Dapp.config=config/%ENVIRONMENT%.properties -Dtest=DeliveryServiceTest'
            }
        }
        stage('Reliability Testing') {
            steps {
                echo 'Running negative, boundary, failure-simulation, and recovery tests...'
                bat 'mvn -B test -Dapp.config=config/%ENVIRONMENT%.properties -Dtest=DeliveryTestingTest'
            }
        }
        stage('Package') {
            steps {
                bat 'mvn -B clean package -DskipTests'
            }
        }
        stage('Deploy') {
            steps {
                script {
                    env.DEPLOYMENT_REPLACED = 'false'
                    env.HAD_PREVIOUS_DEPLOYMENT = 'false'
                    bat '''
                        @echo off
                        if not exist "target\\application.jar" (
                            echo Required artifact target\\application.jar was not created.
                            exit /b 1
                        )
                        if not exist "config\\dev.properties" (
                            echo Missing config\\dev.properties.
                            exit /b 1
                        )
                        if not exist "config\\test.properties" (
                            echo Missing config\\test.properties.
                            exit /b 1
                        )
                        if not exist "%DEPLOY_DIR%" mkdir "%DEPLOY_DIR%"
                        if errorlevel 1 exit /b 1
                        if not exist "%DEPLOY_DIR%\\config" mkdir "%DEPLOY_DIR%\\config"
                        if errorlevel 1 exit /b 1
                        if not exist "%DEPLOY_DIR%\\backup" mkdir "%DEPLOY_DIR%\\backup"
                        if errorlevel 1 exit /b 1
                    '''

                    def hadPrevious = bat(
                        returnStatus: true,
                        script: '@if exist "%DEPLOY_DIR%\\application.jar" (exit /b 0) else (exit /b 1)'
                    ) == 0
                    env.HAD_PREVIOUS_DEPLOYMENT = hadPrevious ? 'true' : 'false'

                    if (hadPrevious) {
                        bat '''
                            @echo off
                            copy /Y "%DEPLOY_DIR%\\application.jar" "%DEPLOY_DIR%\\backup\\previous-application.jar"
                            if errorlevel 1 exit /b 1
                        '''
                    }

                    env.DEPLOYMENT_REPLACED = 'true'
                    bat '''
                        @echo off
                        copy /Y "target\\application.jar" "%DEPLOY_DIR%\\application.jar"
                        if errorlevel 1 exit /b 1
                        copy /Y "config\\dev.properties" "%DEPLOY_DIR%\\config\\dev.properties"
                        if errorlevel 1 exit /b 1
                        copy /Y "config\\test.properties" "%DEPLOY_DIR%\\config\\test.properties"
                        if errorlevel 1 exit /b 1
                        if not exist "%DEPLOY_DIR%\\application.jar" exit /b 1
                        if not exist "%DEPLOY_DIR%\\config\\dev.properties" exit /b 1
                        if not exist "%DEPLOY_DIR%\\config\\test.properties" exit /b 1
                    '''
                    echo "Deployed application.jar to ${env.DEPLOY_DIR}"
                }
            }
        }
        stage('Run and Verify') {
            steps {
                script {
                    def output = bat(
                        returnStdout: true,
                        script: 'java -Dapp.config="%DEPLOY_DIR%\\config\\%ENVIRONMENT%.properties" -jar "%DEPLOY_DIR%\\application.jar"'
                    ).trim()
                    echo output
                    if (!output.contains("ENV: ${params.ENVIRONMENT}")
                            || !output.contains('REJECTED:')
                            || !output.contains('Order DEL-OVER reassigned to courier')) {
                        error "Smoke test did not confirm the selected environment: ${params.ENVIRONMENT}"
                    }
                }
            }
        }
    }
    post {
        failure {
            script {
                echo "Rollback state: replaced=${env.DEPLOYMENT_REPLACED}, hadPrevious=${env.HAD_PREVIOUS_DEPLOYMENT}"
                if (env.DEPLOYMENT_REPLACED == 'true') {
                    if (env.HAD_PREVIOUS_DEPLOYMENT == 'true') {
                        def backupExists = bat(
                            returnStatus: true,
                            script: '@if exist "%DEPLOY_DIR%\\backup\\previous-application.jar" (exit /b 0) else (exit /b 1)'
                        ) == 0
                        if (backupExists) {
                            echo 'Deployment verification failed; restoring previous application.jar.'
                            bat 'copy /Y "%DEPLOY_DIR%\\backup\\previous-application.jar" "%DEPLOY_DIR%\\application.jar"'
                        } else {
                            error 'Deployment failed and the previous JAR is unavailable; rollback could not be performed.'
                        }
                    } else {
                        echo 'Deployment verification failed and no previous JAR exists; removing the unverified application.'
                        bat '''
                            @echo off
                            if exist "%DEPLOY_DIR%\\application.jar" del /F /Q "%DEPLOY_DIR%\\application.jar"
                            if errorlevel 1 exit /b 1
                        '''
                    }
                }
            }
        }
    }
}
