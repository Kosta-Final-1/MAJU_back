package web.mvc.maju_back.member;

import java.sql.Connection;
import java.sql.SQLException;

import javax.sql.DataSource;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.DependsOn;
import org.springframework.stereotype.Component;

/** JPA가 테이블을 재생성할 때 create_member.sql의 PostgreSQL 부분 고유 인덱스도 복원합니다. */
@Component
@DependsOn("entityManagerFactory")
class MemberEmailIndexInitializer implements InitializingBean {

    private final DataSource dataSource;
    private final String ddlMode;

    MemberEmailIndexInitializer(DataSource dataSource,
            @Value("${spring.jpa.hibernate.ddl-auto:none}") String ddlMode) {
        this.dataSource = dataSource;
        this.ddlMode = ddlMode;
    }

    @Override
    public void afterPropertiesSet() throws SQLException {
        if (!"create".equals(ddlMode) && !"create-drop".equals(ddlMode)) {
            return;
        }
        try (Connection connection = dataSource.getConnection()) {
            if (!"PostgreSQL".equals(connection.getMetaData().getDatabaseProductName())) {
                return;
            }
            try (var statement = connection.createStatement()) {
                statement.execute("""
                        CREATE UNIQUE INDEX IF NOT EXISTS uq_members_email ON public.members (email)
                        WHERE status = 'ACTIVE' AND delete_at IS NULL
                        """);
            }
        }
    }
}
