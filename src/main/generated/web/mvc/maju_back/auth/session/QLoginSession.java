package web.mvc.maju_back.auth.session;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;


/**
 * QLoginSession is a Querydsl query type for LoginSession
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QLoginSession extends EntityPathBase<LoginSession> {

    private static final long serialVersionUID = -1548558506L;

    public static final QLoginSession loginSession = new QLoginSession("loginSession");

    public final DateTimePath<java.time.Instant> createdAt = createDateTime("createdAt", java.time.Instant.class);

    public final DateTimePath<java.time.Instant> expiresAt = createDateTime("expiresAt", java.time.Instant.class);

    public final ComparablePath<java.util.UUID> id = createComparable("id", java.util.UUID.class);

    public final NumberPath<Long> memberId = createNumber("memberId", Long.class);

    public final DateTimePath<java.time.Instant> revokedAt = createDateTime("revokedAt", java.time.Instant.class);

    public QLoginSession(String variable) {
        super(LoginSession.class, forVariable(variable));
    }

    public QLoginSession(Path<? extends LoginSession> path) {
        super(path.getType(), path.getMetadata());
    }

    public QLoginSession(PathMetadata metadata) {
        super(LoginSession.class, metadata);
    }

}

