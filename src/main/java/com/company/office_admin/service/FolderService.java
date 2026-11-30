package com.company.office_admin.service;

import com.company.office_admin.dto.*;
import com.company.office_admin.entity.DashboardFolder;
import com.company.office_admin.entity.FolderRecord;
import com.company.office_admin.entity.SocialAccount;
import com.company.office_admin.entity.SocialPost;
import com.company.office_admin.repository.DashboardFolderRepository;
import com.company.office_admin.repository.FolderRecordRepository;
import com.company.office_admin.repository.SocialAccountRepository;
import com.company.office_admin.repository.SocialPostRepository;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
public class FolderService {

    private final DashboardFolderRepository folderRepository;
    private final FolderRecordRepository recordRepository;
    private final SocialPostRepository postRepository;
    private final SocialAccountRepository accountRepository;

    public FolderService(DashboardFolderRepository folderRepository,
                         FolderRecordRepository recordRepository,
                         SocialPostRepository postRepository,
                         SocialAccountRepository accountRepository) {
        this.folderRepository = folderRepository;
        this.recordRepository = recordRepository;
        this.postRepository = postRepository;
        this.accountRepository = accountRepository;
    }

    @PostConstruct
    public void init() {
        seedDefaultFoldersIfEmpty();
        ensureGraphicStudioExists();
        ensureVideoStudioExists();
        ensureCreatorStudioExists();
    }

    @Transactional(readOnly = true)
    public List<FolderDto> getAllFolders() {
        return folderRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(this::toFolderDto)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public Optional<DashboardFolder> getFolderById(Long id) {
        return folderRepository.findById(id);
    }

    @Transactional(readOnly = true)
    public List<FolderRecordDto> getFolderRecords(Long folderId) {
        return recordRepository.findByFolderIdOrderByCreatedAtDesc(folderId).stream()
                .map(this::toRecordDto)
                .collect(Collectors.toList());
    }

    @Transactional
    public DashboardFolder createFolder(CreateFolderRequest request) {
        DashboardFolder folder = new DashboardFolder(
                request.getName() != null && !request.getName().trim().isEmpty() ? request.getName().trim() : "Untitled Folder",
                request.getDescription(),
                request.getColor() != null && !request.getColor().trim().isEmpty() ? request.getColor() : "#4f46e5",
                request.getIcon() != null && !request.getIcon().trim().isEmpty() ? request.getIcon() : "folder"
        );
        return folderRepository.save(folder);
    }

    @Transactional
    public Optional<DashboardFolder> updateFolder(Long id, CreateFolderRequest request) {
        return folderRepository.findById(id).map(folder -> {
            if (request.getName() != null && !request.getName().trim().isEmpty()) {
                folder.setName(request.getName().trim());
            }
            if (request.getDescription() != null) {
                folder.setDescription(request.getDescription().trim());
            }
            if (request.getColor() != null && !request.getColor().trim().isEmpty()) {
                folder.setColor(request.getColor());
            }
            if (request.getIcon() != null && !request.getIcon().trim().isEmpty()) {
                folder.setIcon(request.getIcon());
            }
            folder.setUpdatedAt(LocalDateTime.now());
            return folderRepository.save(folder);
        });
    }

    @Transactional
    public boolean deleteFolder(Long id) {
        if (folderRepository.existsById(id)) {
            folderRepository.deleteById(id);
            return true;
        }
        return false;
    }

    @Transactional
    public Optional<FolderRecordDto> addRecord(Long folderId, AddRecordRequest request) {
        return folderRepository.findById(folderId).map(folder -> {
            String itemType = request.getItemType() != null ? request.getItemType() : "NOTE";
            if (request.getMediaUrl() != null && !request.getMediaUrl().isBlank() && "NOTE".equalsIgnoreCase(itemType)) {
                itemType = request.getMediaType() != null && request.getMediaType().toLowerCase().contains("video") ? "VIDEO" : "IMAGE";
            }

            FolderRecord record = new FolderRecord(
                    folder,
                    itemType,
                    request.getItemId(),
                    request.getTitle() != null ? request.getTitle() : "Untitled Record",
                    request.getSubtitle(),
                    request.getContent(),
                    request.getMediaUrl(),
                    request.getMediaType(),
                    request.getBadge() != null ? request.getBadge() : "Active",
                    request.getBadgeColor() != null ? request.getBadgeColor() : "primary"
            );
            FolderRecord saved = recordRepository.save(record);
            folder.setUpdatedAt(LocalDateTime.now());
            folderRepository.save(folder);
            return toRecordDto(saved);
        });
    }

    @Transactional
    public boolean deleteRecord(Long folderId, Long recordId) {
        return recordRepository.findById(recordId)
                .filter(record -> record.getFolder().getId().equals(folderId))
                .map(record -> {
                    recordRepository.delete(record);
                    folderRepository.findById(folderId).ifPresent(f -> {
                        f.setUpdatedAt(LocalDateTime.now());
                        folderRepository.save(f);
                    });
                    return true;
                }).orElse(false);
    }

    @Transactional
    public Optional<FolderRecordDto> tagPostToFolder(Long folderId, Long postId) {
        Optional<DashboardFolder> folderOpt = folderRepository.findById(folderId);
        Optional<SocialPost> postOpt = postRepository.findById(postId);

        if (folderOpt.isEmpty() || postOpt.isEmpty()) {
            return Optional.empty();
        }

        DashboardFolder folder = folderOpt.get();
        SocialPost post = postOpt.get();

        // Check if already tagged to avoid duplicate
        List<FolderRecord> existing = recordRepository.findByFolderIdOrderByCreatedAtDesc(folderId);
        for (FolderRecord rec : existing) {
            if ("POST".equalsIgnoreCase(rec.getItemType()) && postId.equals(rec.getItemId())) {
                return Optional.of(toRecordDto(rec));
            }
        }

        String badge = post.getStatus() != null ? post.getStatus() : "POST";
        String badgeColor = "PUBLISHED".equalsIgnoreCase(post.getStatus()) ? "success"
                : ("SCHEDULED".equalsIgnoreCase(post.getStatus()) ? "warning" : "info");

        String subtitle = post.getPlatform() + " • " + (post.getAccountHandle() != null ? post.getAccountHandle() : "");

        FolderRecord record = new FolderRecord(
                folder,
                "POST",
                post.getId(),
                post.getTitle(),
                subtitle,
                post.getCaption(),
                post.getMediaUrl(),
                post.getMediaType(),
                badge,
                badgeColor
        );

        FolderRecord saved = recordRepository.save(record);
        folder.setUpdatedAt(LocalDateTime.now());
        folderRepository.save(folder);
        return Optional.of(toRecordDto(saved));
    }

    @Transactional
    public Optional<FolderRecordDto> tagAccountToFolder(Long folderId, Long accountId) {
        Optional<DashboardFolder> folderOpt = folderRepository.findById(folderId);
        Optional<SocialAccount> accountOpt = accountRepository.findById(accountId);

        if (folderOpt.isEmpty() || accountOpt.isEmpty()) {
            return Optional.empty();
        }

        DashboardFolder folder = folderOpt.get();
        SocialAccount account = accountOpt.get();

        String subtitle = account.getPlatform() + " • " + (account.getFollowersCount() != null ? account.getFollowersCount() + " followers" : "");
        String badge = account.isConnected() ? "Connected" : "Disconnected";
        String badgeColor = account.isConnected() ? "success" : "secondary";

        FolderRecord record = new FolderRecord(
                folder,
                "ACCOUNT",
                account.getId(),
                account.getHandle(),
                subtitle,
                "Profile URL: " + account.getProfileUrl(),
                badge,
                badgeColor
        );

        FolderRecord saved = recordRepository.save(record);
        folder.setUpdatedAt(LocalDateTime.now());
        folderRepository.save(folder);
        return Optional.of(toRecordDto(saved));
    }

    @Transactional
    public void seedDefaultFoldersIfEmpty() {
        // No hardcoded sample folders or dummy records
    }

    @Transactional
    public DashboardFolder ensureGraphicStudioExists() {
        Optional<DashboardFolder> existing = folderRepository.findFirstByNameContainingIgnoreCase("Graphic Studio");
        DashboardFolder folder;
        if (existing.isPresent()) {
            folder = existing.get();
        } else {
            // Fallback check for previously created Designer Vault
            Optional<DashboardFolder> legacy = folderRepository.findFirstByNameContainingIgnoreCase("Designer Vault");
            if (legacy.isPresent()) {
                folder = legacy.get();
                folder.setName("Graphic Studio");
                folder.setDescription("Feed carousels, social banners, infographics, YouTube thumbnails, and brand kits");
                folder.setColor("#ec4899");
                folder.setIcon("palette");
                folder = folderRepository.save(folder);
            } else {
                folder = new DashboardFolder(
                        "Graphic Studio",
                        "Feed carousels, social banners, infographics, YouTube thumbnails, and brand kits",
                        "#ec4899",
                        "palette"
                );
                folder = folderRepository.save(folder);
            }
        }

        if (recordRepository.findByFolderIdOrderByCreatedAtDesc(folder.getId()).isEmpty()) {
            recordRepository.save(new FolderRecord(folder, "CAROUSEL", null,
                    "Product Roadmap Carousel (1080x1080)", "5-Slide LinkedIn & IG Carousel",
                    "Palette: Indigo & Slate. Slide 1: Hook, Slide 2-4: Key Features, Slide 5: CTA",
                    "https://images.unsplash.com/photo-1618005182384-a83a8bd57fbe?w=800&q=80",
                    "Image", "Approved", "success"));
            recordRepository.save(new FolderRecord(folder, "BANNER", null,
                    "Q1 Milestone Announcement Banner (1200x628)", "Landscape Feed & Newsletter Banner",
                    "Dimensions: 1200x628. Includes vector badges and dark/light logo variations",
                    "https://images.unsplash.com/photo-1557804506-669a67965ba0?w=800&q=80",
                    "Image", "Ready", "primary"));
            recordRepository.save(new FolderRecord(folder, "THUMBNAIL", null,
                    "YouTube Tech Deep-Dive Thumbnail (1280x720)", "High-CTR 16:9 Video Thumbnail",
                    "Bold typography, high contrast cutouts, optimized for mobile YouTube app",
                    "https://images.unsplash.com/photo-1550745165-9bc0b252726f?w=800&q=80",
                    "Image", "In Review", "warning"));
        }
        return folder;
    }

    @Transactional
    public DashboardFolder ensureVideoStudioExists() {
        Optional<DashboardFolder> existing = folderRepository.findFirstByNameContainingIgnoreCase("Video");
        DashboardFolder folder;
        if (existing.isPresent()) {
            folder = existing.get();
        } else {
            folder = new DashboardFolder(
                    "Video & Motion Studio",
                    "Instagram Reels, TikToks, YouTube Shorts, motion animations, and video cuts",
                    "#8b5cf6",
                    "film"
            );
            folder = folderRepository.save(folder);
        }

        if (recordRepository.findByFolderIdOrderByCreatedAtDesc(folder.getId()).isEmpty()) {
            recordRepository.save(new FolderRecord(folder, "REEL", null,
                    "Feature Spotlight Reel (9:16 Vertical)", "1080x1920 | 28s | Fast-Paced Cut",
                    "Hook: 'Stop spending 4 hours scheduling posts...' Trending lofi audio overlay",
                    "https://assets.mixkit.co/videos/preview/mixkit-software-developer-working-on-code-screen-close-up-43093-large.mp4",
                    "Video", "Reel / 9:16", "purple"));
            recordRepository.save(new FolderRecord(folder, "MOTION", null,
                    "Animated Logo Intro Sting & Outro", "1080x1920 (9:16) & 1920x1080 (16:9)",
                    "3-second 60fps kinetic typography sting with transparent alpha channel",
                    "https://assets.mixkit.co/videos/preview/mixkit-hands-holding-a-smartphone-with-a-green-screen-42999-large.mp4",
                    "Video", "Shorts", "primary"));
            recordRepository.save(new FolderRecord(folder, "BROLL", null,
                    "Workspace Coffee & Keyboard B-Roll", "4K 60fps Slow-Motion Overlay Footage",
                    "Aesthetic office aesthetic for voiceover background and text overlays",
                    "https://assets.mixkit.co/videos/preview/mixkit-hands-typing-on-a-laptop-keyboard-42981-large.mp4",
                    "Video", "B-Roll", "info"));
        }
        return folder;
    }

    @Transactional
    public DashboardFolder ensureDesignerVaultExists() {
        return ensureGraphicStudioExists();
    }

    @Transactional
    public DashboardFolder ensureCreatorStudioExists() {
        Optional<DashboardFolder> existing = folderRepository.findFirstByNameContainingIgnoreCase("Creator Studio");
        DashboardFolder folder;
        if (existing.isPresent()) {
            folder = existing.get();
        } else {
            folder = new DashboardFolder(
                    "Creator Studio",
                    "Video hooks, script outlines, caption variations, and viral copy drafts",
                    "#f97316",
                    "creator"
            );
            folder = folderRepository.save(folder);
        }

        if (recordRepository.findByFolderIdOrderByCreatedAtDesc(folder.getId()).isEmpty()) {
            recordRepository.save(new FolderRecord(folder, "SCRIPT", null,
                    "High-Retention Video Hook Framework", "Short-Form Video Hook Blueprint",
                    "Hook 1: 'Here is what 99% of developers get wrong about cloud automation...'\nHook 2: 'If you are still manually deploying, watch this.'\nCall to Action: 'Comment CODE for the open-source repo.'",
                    "",
                    "Copy", "Polished", "primary"));
            recordRepository.save(new FolderRecord(folder, "COPY", null,
                    "LinkedIn Founder Announcement Copy", "Long-Form Thought Leadership Post",
                    "Story arc: The problem with fragmented social tooling -> What we learned from 100 customer interviews -> How CodeMetric solves it.\nIncludes 5 bulleted takeaway points and conversation-starter question.",
                    "",
                    "Copy", "Ready to Post", "success"));
            recordRepository.save(new FolderRecord(folder, "DRAFT", null,
                    "Viral Carousel Script: 5 Engineering Principles", "10-Slide Carousel Outline",
                    "Slide 1: Speed is a feature.\nSlide 2: Simplicity scales.\nSlide 3: Observability over guesswork.\nSlide 4: Automate the mundane.\nSlide 5: Build in public.",
                    "",
                    "Copy", "Draft", "warning"));
        }
        return folder;
    }

    @Transactional(readOnly = true)
    public List<FolderRecordDto> getGraphicRecords() {
        DashboardFolder folder = ensureGraphicStudioExists();
        return getFolderRecords(folder.getId());
    }

    @Transactional(readOnly = true)
    public List<FolderRecordDto> getVideoRecords() {
        DashboardFolder folder = ensureVideoStudioExists();
        return getFolderRecords(folder.getId());
    }

    @Transactional(readOnly = true)
    public List<FolderRecordDto> getDesignerRecords() {
        return getGraphicRecords();
    }

    @Transactional(readOnly = true)
    public List<FolderRecordDto> getCreatorRecords() {
        DashboardFolder folder = ensureCreatorStudioExists();
        return getFolderRecords(folder.getId());
    }

    @Transactional(readOnly = true)
    public DashboardFolder getGraphicFolder() {
        return ensureGraphicStudioExists();
    }

    @Transactional(readOnly = true)
    public DashboardFolder getVideoFolder() {
        return ensureVideoStudioExists();
    }

    @Transactional(readOnly = true)
    public DashboardFolder getDesignerFolder() {
        return ensureGraphicStudioExists();
    }

    @Transactional(readOnly = true)
    public DashboardFolder getCreatorFolder() {
        return ensureCreatorStudioExists();
    }

    public FolderDto toFolderDto(DashboardFolder folder) {
        return new FolderDto(
                folder.getId(),
                folder.getName(),
                folder.getDescription(),
                folder.getColor(),
                folder.getIcon(),
                recordRepository.findByFolderIdOrderByCreatedAtDesc(folder.getId()).size(),
                folder.getCreatedAtFormatted()
        );
    }

    public FolderRecordDto toRecordDto(FolderRecord record) {
        return new FolderRecordDto(
                record.getId(),
                record.getFolder() != null ? record.getFolder().getId() : null,
                record.getItemType(),
                record.getItemId(),
                record.getTitle(),
                record.getSubtitle(),
                record.getContent(),
                record.getMediaUrl(),
                record.getMediaType(),
                record.getBadge(),
                record.getBadgeColor(),
                record.getCreatedAtFormatted()
        );
    }
}
