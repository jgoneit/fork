package io.github.jgoneit.fork;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@OpenAPIDefinition(
        info = @Info(
                title = "Fork 여행 계획 API",
                version = "v1",
                description = "장소를 등록하고 여행 계획을 생성·편집·공개·복제하는 API입니다. "
                        + "X-Demo-Owner-Id는 데모용 소유자 식별자이며 인증 수단이 아닙니다."
        ),
        tags = {
                @Tag(name = "장소", description = "여행 계획에서 참조할 장소를 등록하고 조회합니다."),
                @Tag(name = "여행 계획", description = "소유자의 여행 계획과 일정 항목을 생성하고 편집합니다."),
                @Tag(name = "공유 계획", description = "여행 계획의 공개 스냅샷을 발행·조회·복제합니다.")
        }
)
public class OpenApiConfiguration {
}
