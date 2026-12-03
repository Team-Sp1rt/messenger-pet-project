package messenger.backend.services;

import messenger.backend.clients.GoogleSafeBrowsingClient;
import messenger.backend.exceptions.services.LinkCheckUnavailableException;
import messenger.backend.generated.model.CheckLinkResponse;
import messenger.backend.generated.model.CheckLinkResponse.StatusEnum;
import org.springframework.stereotype.Service;

@Service
public class LinkSafetyService {

    private final GoogleSafeBrowsingClient safeBrowsingClient;

    public LinkSafetyService(GoogleSafeBrowsingClient safeBrowsingClient) {
        this.safeBrowsingClient = safeBrowsingClient;
    }

    public CheckLinkResponse checkLink(String url) {
        var result = safeBrowsingClient.check(url);

        StatusEnum status = switch (result.status()) {
            case NO_THREATS_FOUND -> StatusEnum.NO_THREATS_FOUND;
            case THREAT_FOUND -> StatusEnum.THREAT_FOUND;
            case UNAVAILABLE -> throw new LinkCheckUnavailableException();
        };

        return new CheckLinkResponse(status, result.threatTypes());
    }
}