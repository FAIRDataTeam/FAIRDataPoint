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

import org.fairdatateam.fairdatapoint.migration.mongodb.development.ResourceDefinitionFixtures;
import org.fairdatateam.fairdatapoint.common.error.ValidationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.validation.BindException;

import java.util.List;
import java.util.Optional;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.core.Is.is;
import static org.hamcrest.core.IsEqual.equalTo;
import static org.hamcrest.core.IsNull.notNullValue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class ResourceDefinitionValidatorTest {

    @Mock
    private ResourceDefinitionRepository resourceDefinitionRepository;

    @Mock
    private ResourceDefinitionCache resourceDefinitionCache;

    @InjectMocks
    private ResourceDefinitionValidator resourceDefinitionValidator;

    @InjectMocks
    private ResourceDefinitionFixtures resourceDefinitionFixtures;

    @Test
    public void nameUniqueness() throws BindException {
        // GIVEN: Prepare reqDto
        ResourceDefinition reqDto = resourceDefinitionFixtures.fdpDefinition();
        reqDto.setChildren(List.of());

        // AND: Prepare database
        when(resourceDefinitionRepository.findByName(reqDto.getName()))
                .thenReturn(Optional.of(resourceDefinitionFixtures.fdpDefinition()));

        // WHEN:
        resourceDefinitionValidator.validate(reqDto);

        // THEN:
        // Nothing to check
    }

    @Test
    public void nameUniquenessBreach() {
        // GIVEN: Prepare reqDto
        ResourceDefinition reqDto = resourceDefinitionFixtures.ontologyDefinition();

        // AND: Prepare database
        when(resourceDefinitionRepository.findByName(reqDto.getName()))
                .thenReturn(Optional.of(resourceDefinitionFixtures.fdpDefinition()));

        // WHEN:
        BindException exception = assertThrows(
                BindException.class,
                () -> resourceDefinitionValidator.validate(reqDto)
        );

        // THEN:
        assertThat(exception.getBindingResult().getFieldError("name"), is(notNullValue()));
    }

    @Test
    public void urlPrefixUniqueness() throws BindException {
        // GIVEN: Prepare reqDto
        ResourceDefinition reqDto = resourceDefinitionFixtures.fdpDefinition();
        reqDto.setChildren(List.of());

        // AND: Prepare database
        when(resourceDefinitionRepository.findByName(reqDto.getName()))
                .thenReturn(Optional.empty());
        when(resourceDefinitionRepository.findByUrlPrefix(reqDto.getUrlPrefix()))
                .thenReturn(Optional.of(resourceDefinitionFixtures.fdpDefinition()));

        // WHEN:
        resourceDefinitionValidator.validate(reqDto);

        // THEN:
        // Nothing to check
    }

    @Test
    public void urlPrefixUniquenessBreach() {
        // GIVEN: Prepare reqDto
        ResourceDefinition reqDto = resourceDefinitionFixtures.ontologyDefinition();

        // AND: Prepare database
        when(resourceDefinitionRepository.findByName(reqDto.getName()))
                .thenReturn(Optional.empty());
        when(resourceDefinitionRepository.findByUrlPrefix(reqDto.getUrlPrefix()))
                .thenReturn(Optional.of(resourceDefinitionFixtures.fdpDefinition()));

        // WHEN:
        BindException exception = assertThrows(
                BindException.class,
                () -> resourceDefinitionValidator.validate(reqDto)
        );

        // THEN:
        assertThat(exception.getBindingResult().getFieldError("urlPrefix"), is(notNullValue()));
    }

    @Test
    public void nonExistingChild() {
        // GIVEN: Prepare resource
        ResourceDefinition resourceDefinition = resourceDefinitionFixtures.ontologyDefinition();
        ContainerDefinition invalidContainer = new ContainerDefinition("nonExistingChild", "", null);
        resourceDefinition.setChildren(List.of(invalidContainer));

        // AND: Prepare database
        when(resourceDefinitionRepository.findByName(resourceDefinition.getName()))
                .thenReturn(Optional.empty());
        when(resourceDefinitionRepository.findByUrlPrefix(resourceDefinition.getUrlPrefix()))
                .thenReturn(Optional.empty());
        when(resourceDefinitionCache.getByUuid(invalidContainer.getResourceDefinitionUuid()))
                .thenReturn(null);

        // WHEN:
        ValidationException exception = assertThrows(
                ValidationException.class,
                () -> resourceDefinitionValidator.validate(resourceDefinition)
        );

        // THEN:
        assertThat(exception.getMessage(), is(equalTo("Child doesn't exist")));
    }

    @Test
    public void existingDependencyCycle() {
        // GIVEN: Prepare resource definitions
        ResourceDefinition fdpDefinition = resourceDefinitionFixtures.fdpDefinition();
        ResourceDefinition catalogDefinition = resourceDefinitionFixtures.catalogDefinition();
        ResourceDefinition datasetDefinition = resourceDefinitionFixtures.datasetDefinition();

        ContainerDefinition invalidContainer = new ContainerDefinition(fdpDefinition.getUuid(), "", null);
        datasetDefinition.setChildren(List.of(invalidContainer));

        // AND: Prepare database
        when(resourceDefinitionRepository.findByName(catalogDefinition.getName()))
                .thenReturn(Optional.empty());
        when(resourceDefinitionRepository.findByUrlPrefix(catalogDefinition.getUrlPrefix()))
                .thenReturn(Optional.empty());
        when(resourceDefinitionCache.getByUuid(fdpDefinition.getUuid()))
                .thenReturn(fdpDefinition);
        when(resourceDefinitionCache.getByUuid(datasetDefinition.getUuid()))
                .thenReturn(datasetDefinition);

        // WHEN:
        ValidationException exception = assertThrows(
                ValidationException.class,
                () -> resourceDefinitionValidator.validate(catalogDefinition)
        );

        // THEN:
        assertThat(exception.getMessage(), is(equalTo("Detected dependency cycle through child")));
    }

}
