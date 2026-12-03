package messenger.backend.controllers;

import messenger.backend.generated.api.LinksApi;
import messenger.backend.generated.model.CheckLinkRequest;
import messenger.backend.generated.model.CheckLinkResponse;
import messenger.backend.services.LinkSafetyService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class LinksController implements LinksApi {

    private final LinkSafetyService linkSafetyService;

    public LinksController(LinkSafetyService linkSafetyService) {
        this.linkSafetyService = linkSafetyService;
    }

    @Override
    public ResponseEntity<CheckLinkResponse> checkLink(CheckLinkRequest request) {
        return ResponseEntity.ok(linkSafetyService.checkLink(request.getUrl()));
    }
}