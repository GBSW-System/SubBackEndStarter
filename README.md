# SubBackEndStarter

SBE 서브 백엔드용 Spring Boot 스타터입니다. 서비스 코드로 `/api/{서비스 코드}` 경로를 만들고, SBE 코어를 통한 사용자 위임 검증과 서비스 포트 보고를 지원합니다.

## 빌드 및 테스트

JDK 25와 Spring Boot 4.2.0을 사용합니다. Gradle은 저장소에 포함된 Wrapper로 실행할 수 있습니다.

```bash
git clone https://github.com/GBSW-System/SubBackEndStarter.git
cd SubBackEndStarter
./gradlew clean build
```

Windows에서는 `gradlew.bat clean build`를 실행합니다. 스타터의 테스트만 실행하려면 `./gradlew test`를 사용합니다.

## 서브 백엔드에 추가하기

스타터와 서블릿 기반 Spring Boot 앱을 같은 상위 폴더에 둡니다. 앱의 `settings.gradle.kts`에 아래 줄을 추가합니다. 스타터를 다른 위치에 클론했다면 상대 경로를 바꿉니다.

```kotlin
includeBuild("../SubBackEndStarter")
```

서브 백엔드 앱은 **JDK 25**, **Spring Boot 4.2.0**, `spring-boot-starter-webmvc`, `sbe-spring-boot-starter`가 필요합니다. 아래 설정을 앱의 `build.gradle.kts`에 적용합니다.

```kotlin
plugins {
    java
    id("org.springframework.boot") version "4.2.0"
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

repositories {
    mavenCentral()
}

dependencies {
    implementation(platform("org.springframework.boot:spring-boot-dependencies:4.2.0"))
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("com.mirukusora26.sbe:sbe-spring-boot-starter:0.1.0")
}
```

`platform(...)`은 Spring Boot BOM으로 의존성 버전을 맞춥니다. 앱에 `io.spring.dependency-management` 등으로 같은 BOM을 이미 적용했다면 이 줄을 생략합니다. `spring-boot-starter-restclient`와 `spring-boot-web-server`는 공용 스타터가 가져오므로 앱에서 따로 선언할 필요가 없습니다.

`@SpringBootApplication`이 스캔하는 패키지에 아래 설정을 추가합니다. `example`은 SBE 코어에 등록한 서비스 코드로 바꿉니다.

```java
import com.mirukusora26.sbe.starter.SubBackend;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class ServiceConfig {
    @Bean
    SubBackend subBackend() {
        return new SubBackend("example");
    }
}
```

컨트롤러에서 `@GetMapping("/ping")`을 선언하면 `GET /api/example/ping`으로 호출할 수 있습니다. `./gradlew bootRun`은 서브 백엔드 앱의 폴더에서 실행합니다.

## SBE 코어 연결

공개 API를 로컬에서 개발할 때는 서비스 토큰을 비워 둘 수 있습니다. 위임이 필요한 API 또는 포트 보고를 사용하려면 코어에서 서비스 ID와 서비스 계정 토큰을 발급받아 앱 실행 환경에 설정합니다.

| 환경 변수 | 용도 |
| --- | --- |
| `SBE_API_URL` | 코어 기본 URL. 예를 들어 `https://core.example.org`. 스타터가 `/api/sbe`를 붙입니다. |
| `SBE_SERVICE_ID` | 코어에 등록된 서비스의 숫자 ID |
| `SBE_SERVICE_TOKEN` | 서비스 계정 토큰. 실행 환경의 비밀 값으로 관리합니다. |
| `SBE_PUBLISHED_HTTP_PORT` | 외부 공개 포트가 앱의 실제 수신 포트와 다를 때 지정합니다. |
| `SBE_PORT_REPORT_INTERVAL` | 포트 보고 주기. 기본 `30s`이며 `90s`보다 짧아야 합니다. |

로컬 코어가 HTTP로 실행 중이면 `SBE_API_URL=http://127.0.0.1:8080`과 `SBE_ALLOW_LOOPBACK_HTTP=true`를 함께 설정합니다. 포트 보고를 사용하려면 서비스 계정에 `ports.report` 권한을 부여합니다.

사용자 권한이 필요한 핸들러에서는 `CoreDelegationClient`를 주입받아 `requireUser(authorization, "sample.manage")`처럼 요청의 `Authorization` 헤더와 해당 API의 scope를 전달합니다. 검증에 성공하면 코어에서 확인한 사용자 ID를 `long`으로 반환합니다.
