/**
 * The MIT License
 * Copyright © 2017 FAIR Data Team
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 */
package org.fairdatateam.fairdatapoint.index;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.fairdatateam.fairdatapoint.index.event.dto.PingDTO;
import org.fairdatateam.fairdatapoint.rdf.RdfRepositoryException;
import org.fairdatateam.fairdatapoint.index.event.Event;
import org.fairdatateam.fairdatapoint.index.entry.IndexEntryService;
import org.fairdatateam.fairdatapoint.index.event.EventService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@Tag(name = "Index")
@Slf4j
@RestController
@RequestMapping("/")
@RequiredArgsConstructor
public class IndexPingController {

    private final EventService eventService;

    private final IndexEntryService indexEntryService;

    @Operation(
            description = """
                    Ping this index endpoint to register a new FAIR Data Point.
                    A rate limit applies, both per IP, within a period of time, and per URL in the request body.""",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    description = "Ping payload with FAIR Data Point URL",
                    required = true,
                    content = @Content(
                            mediaType = "application/json",
                            examples = {
                                @ExampleObject(value = "{\"clientUrl\": \"https://fdp.example.org\"}")
                            },
                            schema = @Schema(
                                    type = "object",
                                    title = "Ping",
                                    implementation = PingDTO.class
                            )
                    )
            ),
            responses = {
                @ApiResponse(responseCode = "204", description = "Ping accepted (no content)"),
                @ApiResponse(responseCode = "400", description = "Invalid ping format"),
                @ApiResponse(responseCode = "429", description = "Rate limit exceeded")
            }
    )
    @PostMapping(
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public ResponseEntity<Void> receivePing(
            @RequestBody @Valid PingDTO pingDTO,
            HttpServletRequest request
    ) throws RdfRepositoryException {
        final String clientUrl = pingDTO.getClientUrl();
        final String remoteAddr = request.getRemoteAddr();
        log.info("Received ping from {}", remoteAddr);
        eventService.checkPingRateLimit(remoteAddr);
        final Event event = eventService.createIncomingPingEvent(clientUrl, request);
        log.info("Triggering metadata retrieval for {}", event.getRelatedTo().getClientUrl());
        // metadata retrieval and harvesting are asynchronous so they run concurrently
        // (note that the actual HTTP requests do block the individual threads)
        eventService.triggerMetadataRetrieval(event);
        indexEntryService.harvest(clientUrl);
        return new ResponseEntity<>(HttpStatus.NO_CONTENT);
    }
}
