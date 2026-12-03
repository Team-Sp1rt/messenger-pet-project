package messenger.backend.exceptions.services;

import messenger.backend.exceptions.AppException;
import org.springframework.http.HttpStatus;

public class LinkCheckUnavailableException extends AppException {

    public LinkCheckUnavailableException() {
        super(
                "LINK_CHECK_UNAVAILABLE",
                HttpStatus.SERVICE_UNAVAILABLE,
                "Link safety check is temporarily unavailable"
        );
    }
}