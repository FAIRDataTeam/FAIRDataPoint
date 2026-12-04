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
package org.fairdatateam.fairdatapoint.resource;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.*;
import org.fairdatateam.fairdatapoint.common.util.ValidIri;

/**
 * Defines a membership relation in terms of LDP Direct Container properties.
 * The {@code resourceDefinitionUuid} specifies the {@code ResourceDefinition} for the contained resource type.
 * This resource definition specifies the "URL prefix" that is used to construct the container's subject URI.
 * The {@code relationUri} specifies the membership predicate that is the object of {@code ldp:hasMemberRelation},
 * for example, {@code dcat:dataset} or {@code dcat:distribution}. The {@code GenericMetadataService} uses this
 * {@code relationUri} to manage the actual membership-relations in the triple store (from parent to child).
 * Note that the {@code MetadataEnhancer} also uses the {@code ContainerDefinition} to create *transient* LDP Direct
 * Container statements, but, currently, these are not persisted to the triple store (#858) and the container URIs do
 * not resolve (#842).
 * @see <a href="https://www.w3.org/ns/ldp#hasMemberRelation">ldp:hasMemberRelation</a>
 * @see <a href="https://www.w3.org/TR/ldp/#dfn-linked-data-platform-direct-container">LDP Direct Container</a>
 */
// todo: update javadoc when #858 and/or #842 are fixed
@NoArgsConstructor
@AllArgsConstructor
@Getter
@Setter
@EqualsAndHashCode
@Builder(toBuilder = true)
public class ContainerDefinition {

    @NotBlank
    private String resourceDefinitionUuid;

    @NotBlank
    @ValidIri
    private String relationUri;

    @Valid
    private ContainerDefinitionDisplay listView;

}
