package web.mvc.maju_back.auth.exception;

import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataAccessResourceFailureException;

public class SessionStoreUnavailableException extends DataAccessResourceFailureException {

    public SessionStoreUnavailableException(DataAccessException cause) {
        super("Redis login session operation failed", cause);
    }
}
