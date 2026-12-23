package sn.parkimarket.content.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import sn.parkimarket.common.persistence.BaseEntity;

/** Texte exact d'une révision, conservé pour savoir ce qu'un utilisateur a accepté. */
@Entity
@Table(name = "content_page_revisions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ContentPageRevision extends BaseEntity {

    @Column(nullable = false, updatable = false)
    private UUID pageId;

    @Column(nullable = false, updatable = false)
    private int revision;

    @Column(nullable = false, updatable = false)
    private String title;

    @Column(nullable = false, updatable = false)
    private String body;

    public ContentPageRevision(ContentPage page) {
        this.pageId = page.getId();
        this.revision = page.getRevision();
        this.title = page.getTitle();
        this.body = page.getBody();
    }
}
