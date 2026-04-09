package com.auraops.AuraOps.controller;

import com.auraops.AuraOps.config.JwtProvider;
import com.auraops.AuraOps.model.Project;
import com.auraops.AuraOps.repository.ProjectRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/projects")
public class ProjectController {

    private final ProjectRepository projectRepository;
    private final JwtProvider jwtProvider;
    private final com.auraops.AuraOps.repository.UserRepository userRepository;

    public ProjectController(ProjectRepository projectRepository,
                             JwtProvider jwtProvider,
                             com.auraops.AuraOps.repository.UserRepository userRepository) {
        this.projectRepository = projectRepository;
        this.jwtProvider = jwtProvider;
        this.userRepository = userRepository;
    }

    /** Resolve the currently authenticated user's ID from the email in the JWT principal */
    private String currentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) return null;
        String email = auth.getName(); // email is stored as principal
        return userRepository.findByEmail(email)
                .map(u -> u.getId())
                .orElse(null);
    }

    // GET /api/projects
    @GetMapping
    public ResponseEntity<List<Project>> listProjects() {
        String userId = currentUserId();
        if (userId == null) return ResponseEntity.status(401).build();
        return ResponseEntity.ok(projectRepository.findByUserId(userId));
    }

    // GET /api/projects/:id
    @GetMapping("/{id}")
    public ResponseEntity<?> getProject(@PathVariable String id) {
        String userId = currentUserId();
        Optional<Project> opt = projectRepository.findById(id);
        if (opt.isEmpty()) return ResponseEntity.notFound().build();
        Project p = opt.get();
        if (!p.getUserId().equals(userId)) return ResponseEntity.status(403).build();
        return ResponseEntity.ok(p);
    }

    // POST /api/projects
    @PostMapping
    public ResponseEntity<?> createProject(@RequestBody ProjectRequest req) {
        String userId = currentUserId();
        if (userId == null) return ResponseEntity.status(401).build();

        Project project = new Project();
        project.setName(req.name());
        project.setRepoUrl(req.repoUrl());
        project.setGithubPat(req.githubPat());
        project.setCondition(req.condition() != null ? req.condition() : "on_failure");
        project.setUserId(userId);

        Project saved = projectRepository.save(project);
        return ResponseEntity.ok(saved);
    }

    // PUT /api/projects/:id
    @PutMapping("/{id}")
    public ResponseEntity<?> updateProject(@PathVariable String id,
                                           @RequestBody ProjectRequest req) {
        String userId = currentUserId();
        Optional<Project> opt = projectRepository.findById(id);
        if (opt.isEmpty()) return ResponseEntity.notFound().build();
        Project p = opt.get();
        if (!p.getUserId().equals(userId)) return ResponseEntity.status(403).build();

        if (req.name() != null) p.setName(req.name());
        if (req.repoUrl() != null) p.setRepoUrl(req.repoUrl());
        if (req.githubPat() != null) p.setGithubPat(req.githubPat());
        if (req.condition() != null) p.setCondition(req.condition());

        return ResponseEntity.ok(projectRepository.save(p));
    }

    // DELETE /api/projects/:id
    @DeleteMapping("/{id}")
    public ResponseEntity<?> deleteProject(@PathVariable String id) {
        String userId = currentUserId();
        Optional<Project> opt = projectRepository.findById(id);
        if (opt.isEmpty()) return ResponseEntity.notFound().build();
        Project p = opt.get();
        if (!p.getUserId().equals(userId)) return ResponseEntity.status(403).build();
        projectRepository.delete(p);
        return ResponseEntity.ok(Map.of("message", "Project deleted"));
    }

    // GET /api/projects/:id/stats
    @GetMapping("/{id}/stats")
    public ResponseEntity<?> getStats(@PathVariable String id) {
        String userId = currentUserId();
        Optional<Project> opt = projectRepository.findById(id);
        if (opt.isEmpty()) return ResponseEntity.notFound().build();
        Project p = opt.get();
        if (!p.getUserId().equals(userId)) return ResponseEntity.status(403).build();

        // Return stub stats — extend this with real CI/PR data when available
        Map<String, Object> stats = Map.of(
                "totalRuns", 0,
                "successRate", 0,
                "avgFixTime", "—",
                "openPRs", 0,
                "recentPRs", List.of()
        );
        return ResponseEntity.ok(stats);
    }

    // ─── Request record ──────────────────────────────────
    public record ProjectRequest(String name, String repoUrl, String githubPat, String condition) {}
}
