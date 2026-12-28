package com.medilink.forum.event;

/**
 * Types d'événements publiés par le forum sur l'exchange commun "medilink.events".
 * Convention de l'équipe : medilink.&lt;service&gt;.&lt;ressource&gt;.&lt;action&gt;.v1
 */
public enum ForumEventType {

    /** Nouvelle discussion (consommé par Événement & Volontariat et par Notification). */
    FORUM_POST_CREATED("post.created"),
    /** Nouveau commentaire sur une discussion. */
    FORUM_COMMENT_ADDED("comment.added"),
    /** L'auteur d'une discussion reçoit une réponse d'un autre utilisateur (notification ciblée). */
    FORUM_REPLY_RECEIVED("reply.received"),
    /** Une publication a été signalée. */
    FORUM_POST_REPORTED("post.reported"),
    /** Changement de statut : fermée, masquée, supprimée, republiée. */
    FORUM_POST_STATUS_CHANGED("post.status-changed"),
    /** Commentaire signalé automatiquement par la modération IA (score de toxicité ≥ seuil). */
    FORUM_COMMENT_FLAGGED("comment.flagged"),
    /** Décision de l'administrateur sur un commentaire signalé (APPROVED ou DELETED). */
    FORUM_COMMENT_MODERATED("comment.moderated");

    private final String topic;

    ForumEventType(String topic) {
        this.topic = topic;
    }

    public String routingKey() {
        return "medilink.forum." + topic + ".v1";
    }
}
