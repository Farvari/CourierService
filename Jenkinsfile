pipeline {
    agent any
    tools {
        maven 'Maven-3'
    }
    environment {
        A = "Hello"
    }
    parameters {
        choice(
            name: 'ENVIRONMENT',
            choices: ['dev', 'test'],
            description: 'Окружение приложения: какая конфигурация будет проверена (config/<ENV>.properties)'
        )
    }
    stages {
        stage('Validate Environment') {
            steps {
                script {
                    def envName = params.ENVIRONMENT?.trim()
                    if (!(envName in ['dev', 'test'])) {
                        error "Неподдерживаемое окружение: '${envName}'. Допустимые значения: dev, test"
                    }
                    def cfgPath = "config/${envName}.properties"
                    if (!fileExists(cfgPath)) {
                        error "Файл конфигурации не найден: ${cfgPath}"
                    }
                    env.APP_CONFIG_PATH = cfgPath
                    echo "Selected environment: ${envName}, config file: ${cfgPath}"
                }
            }
        }
        stage('Build') {
            steps {
                bat 'mvn compile'
            }
        }
        stage('Static Analysis') {
            steps {
                bat 'mvn checkstyle:check'
            }
        }
        stage('Configuration Check') {
                    steps {
                        bat '''
                            mvn -q dependency:copy-dependencies -DoutputDirectory=target/dependency
                            java -Dapp.config=%APP_CONFIG_PATH% -cp "target/classes;target/dependency/*" config.ApplicationConfig
                        '''
                    }
                }
                stage('Secret Check') {
                    steps {
                        withCredentials([string(credentialsId: 'DELIVERY_SECRET_TOKEN', variable: 'APP_SECRET_TOKEN')]) {
                            bat 'java -Dapp.config=%APP_CONFIG_PATH% -cp "target/classes;target/dependency/*" config.ApplicationConfig'
                        }
                    }
                }
        stage('Test') {
            steps {
                bat 'mvn test -Dapp.config=%APP_CONFIG_PATH%'
            }
        }
        stage('Package') {
            steps {
                bat 'mvn package -DskipTests -Dapp.config=%APP_CONFIG_PATH%'
                echo "Environment: ${params.ENVIRONMENT}"
                echo "Config path: ${env.APP_CONFIG_PATH}"
                echo A
            }
        }
    }
}