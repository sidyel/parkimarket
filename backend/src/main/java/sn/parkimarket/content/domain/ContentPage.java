package sn.parkimarket.content.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import sn.parkimarket.common.persistence.BaseEntity;

/** F-ADM-51 : page de contenu. Chaque changement du titre ou du texte donne une nouvelle révision. */
@Entity
@Table(name = "content_pages")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ContentPage extends BaseEntity {

    @Column(nullable = false, updatable = false)
    private String slug;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private ContentKind kind;

    @Column(nullable = false)
    private String title;

    @Column(nullable = false)
    private String body;

    @Column(nullable = false)
    private boolean published;

    private Instant publishedAt;

    @Column(nullable = false)
    private int revision;

    public ContentPage(String slug, ContentKind kind, String title, String body) {
        this.slug = slug;
        this.kind = kind;
        this.title = title;
        this.body = body;
        this.revision = 1;
    }

    /** @return vrai si le titre ou le texte a changé : une nouvelle révision existe alors */
    public boolean edit(String newTitle, String newBody, boolean nowPublished, Instant now) {
        boolean changed = !title.equals(newTitle) || !body.equals(newBody);
        if (changed) {
            this.title = newTitle;
            this.body = newBody;
            this.revision++;
        }
        if (nowPublished && !published) {
            this.publishedAt = now;
        }
        this.published = nowPublished;
        return changed;
    }
}
