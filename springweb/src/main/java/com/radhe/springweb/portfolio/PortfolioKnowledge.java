package com.radhe.springweb.portfolio;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

@Component
@ConditionalOnProperty(name = "app.portfolio-chat.enabled", havingValue = "true")
class PortfolioKnowledge {

    private final List<Project> projects;
    private final String profile;

    PortfolioKnowledge(ObjectMapper mapper) throws IOException {
        this.profile = new ClassPathResource("portfolio-profile.txt").getContentAsString(StandardCharsets.UTF_8).strip();
        try (var input = new ClassPathResource("portfolio-projects.json").getInputStream()) {
            this.projects = List.copyOf(mapper.readValue(input, new TypeReference<List<Project>>() {}));
        }
    }

    String profile() {
        return profile;
    }

    List<Project> projects() {
        return projects;
    }

    List<Project> findProjects(String question, String previousQuestion) {
        Set<String> terms = words(question);
        Set<String> previousTerms = words(previousQuestion);
        return projects.stream()
                .map(project -> new Match(project, project.score(terms), project.score(previousTerms)))
                .filter(match -> match.score() > 0 || match.previousScore() > 0)
                .sorted(Comparator.comparingInt(Match::score).reversed()
                        .thenComparing(Comparator.comparingInt(Match::previousScore).reversed()))
                .limit(3)
                .map(Match::project)
                .toList();
    }

    private static Set<String> words(String text) {
        if (text == null) return Set.of();
        return Arrays.stream(text.toLowerCase(Locale.ROOT).split("[^a-z0-9]+"))
                .collect(Collectors.toSet());
    }

    record Project(String id, String title, String facts, Set<String> keywords) {
        int score(Set<String> terms) {
            return (int) keywords.stream().filter(terms::contains).count();
        }
    }

    private record Match(Project project, int score, int previousScore) {}
}
