package com.medilink.forum.config;

import com.medilink.forum.entity.ForumCategory;
import com.medilink.forum.repository.ForumCategoryRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;

/** Crée quelques catégories de santé au premier démarrage (base vide). */
@Component
@ConditionalOnProperty(prefix = "forum", name = "seed-data", havingValue = "true", matchIfMissing = true)
public class DataInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    private final ForumCategoryRepository categoryRepository;

    public DataInitializer(ForumCategoryRepository categoryRepository) {
        this.categoryRepository = categoryRepository;
    }

    @Override
    public void run(String... args) {
        if (categoryRepository.count() > 0) {
            return;
        }
        categoryRepository.saveAll(List.of(
                new ForumCategory("Santé générale", "Questions courantes sur la santé et la prévention"),
                new ForumCategory("Nutrition", "Alimentation, régimes et hydratation"),
                new ForumCategory("Santé mentale", "Stress, anxiété, sommeil et bien-être"),
                new ForumCategory("Maladies chroniques", "Diabète, hypertension, asthme..."),
                new ForumCategory("Don de sang", "Conditions, préparation et expériences de don")
        ));
        log.info("Catégories par défaut du forum créées");
    }
}
