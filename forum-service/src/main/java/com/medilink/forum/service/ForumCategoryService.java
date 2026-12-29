package com.medilink.forum.service;

import com.medilink.forum.dto.CategoryRequest;
import com.medilink.forum.dto.CategoryResponse;
import com.medilink.forum.entity.ForumCategory;
import com.medilink.forum.entity.PostStatus;
import com.medilink.forum.exception.BusinessRuleException;
import com.medilink.forum.exception.DuplicateResourceException;
import com.medilink.forum.exception.ResourceNotFoundException;
import com.medilink.forum.mapper.ForumMapper;
import com.medilink.forum.repository.ForumCategoryRepository;
import com.medilink.forum.repository.ForumPostRepository;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional
public class ForumCategoryService {

    private final ForumCategoryRepository categoryRepository;
    private final ForumPostRepository postRepository;

    public ForumCategoryService(ForumCategoryRepository categoryRepository, ForumPostRepository postRepository) {
        this.categoryRepository = categoryRepository;
        this.postRepository = postRepository;
    }

    @Transactional(readOnly = true)
    public List<CategoryResponse> findAll() {
        return categoryRepository.findAll(Sort.by("name")).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public CategoryResponse findById(Long id) {
        return toResponse(getEntity(id));
    }

    /** Règle : le nom d'une catégorie est unique (sans tenir compte de la casse). */
    public CategoryResponse create(CategoryRequest request) {
        String name = request.name().trim();
        if (categoryRepository.existsByNameIgnoreCase(name)) {
            throw new DuplicateResourceException("Une catégorie nommée '" + name + "' existe déjà");
        }
        ForumCategory category = new ForumCategory(name, normalize(request.description()));
        return toResponse(categoryRepository.save(category));
    }

    public CategoryResponse update(Long id, CategoryRequest request) {
        ForumCategory category = getEntity(id);
        String name = request.name().trim();
        if (categoryRepository.existsByNameIgnoreCaseAndIdNot(name, id)) {
            throw new DuplicateResourceException("Une catégorie nommée '" + name + "' existe déjà");
        }
        category.setName(name);
        category.setDescription(normalize(request.description()));
        return toResponse(categoryRepository.save(category));
    }

    /** Règle : on ne supprime pas une catégorie qui contient encore des publications. */
    public void delete(Long id) {
        ForumCategory category = getEntity(id);
        if (postRepository.countByCategoryId(id) > 0) {
            throw new BusinessRuleException(
                    "Impossible de supprimer la catégorie '" + category.getName() + "' : elle contient des publications");
        }
        categoryRepository.delete(category);
    }

    ForumCategory getEntity(Long id) {
        return categoryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Catégorie", id));
    }

    private CategoryResponse toResponse(ForumCategory c) {
        long count = c.getId() == null ? 0 : postRepository.countByCategoryIdAndStatusNot(c.getId(), PostStatus.DELETED);
        return ForumMapper.toResponse(c, count);
    }

    private static String normalize(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
