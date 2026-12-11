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
package org.fairdatateam.fairdatapoint.index.event;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.fairdatateam.fairdatapoint.index.entry.IndexEntry;
import org.bson.types.ObjectId;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.DBRef;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.Instant;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "event")
public class Event {
    @Id
    private ObjectId id;
    @NotNull
    private UUID uuid = UUID.randomUUID();
    @NotNull
    private EventType type;
    @NotNull
    private Integer version;

    @DBRef
    private Event triggeredBy;
    @DBRef
    private IndexEntry relatedTo;

    // Content (one of those)
    private IncomingPing incomingPing;
    private MetadataRetrieval metadataRetrieval;
    private AdminTrigger adminTrigger;

    @NotNull
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private Instant created = Instant.now();

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private Instant executed;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private Instant finished;

    // todo: Use dedicated Event subclasses instead of this single Event class with varying EventType. Subclasses could
    //  prevent invalid combinations of attributes. Not so easy to fix now because we need to consider existing mongodb
    //  documents. Think of single-table inheritance in the relational-db world.

    public Event(Integer version, IncomingPing incomingPing) {
        this.type = EventType.IncomingPing;
        this.version = version;
        this.incomingPing = incomingPing;
    }

    public Event(Integer version, Event triggerEvent, IndexEntry indexEntry, MetadataRetrieval metadataRetrieval) {
        this.type = EventType.MetadataRetrieval;
        this.version = version;
        this.triggeredBy = triggerEvent;
        this.relatedTo = indexEntry;
        this.metadataRetrieval = metadataRetrieval;
    }

    public Event(Integer version, AdminTrigger adminTrigger) {
        this.type = EventType.AdminTrigger;
        this.version = version;
        this.adminTrigger = adminTrigger;
    }

    public void setExecutedNow() {
        executed = Instant.now();
    }

    public void setFinishedNow() {
        finished = Instant.now();
    }
}
