package com.medilink.forum.service;

import com.medilink.forum.dto.CategoryRequest;
import com.medilink.forum.entity.ForumCategory;
import com.medilink.forum.exception.BusinessRuleException;
import com.medilink.forum.exception.DuplicateResourceException;
import com.medilink.forum.repository.ForumCategoryRepository;
import com.medilink.forum.repository.ForumPostRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ForumCategoryServiceTest {

    @Mock ForumCategoryRepository categoryRepository;
    @Mock ForumPostRepository postRepository;
    @InjectMocks ForumCategoryService categoryService;

    @Test
    void categoryNameMustBeUnique() {
        when(categoryRepository.existsByNameIgnoreCase("Nutrition")).thenReturn(true);

        assertThatThrownBy(() -> categoryService.create(new CategoryRequest(" Nutrition ", null)))
                .isInstanceOf(DuplicateResourceException.class);
        verify(categoryRepository, never()).save(any());
    }

    @Test
    void cannotDeleteCategoryWithPosts() {
        ForumCategory category = new ForumCategory("Nutrition", null);
        category.setId(1L);
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(category));
        when(postRepository.countByCategoryId(1L)).thenReturn(2L);

        assertThatThrownBy(() -> categoryService.delete(1L)).isInstanceOf(BusinessRuleException.class);
        verify(categoryRepository, never()).delete(any());
    }
}
