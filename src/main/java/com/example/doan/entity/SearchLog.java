package com.example.doan.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;

@Entity
@Table(name = "search_logs")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SearchLog {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "search_log_id")
    @com.fasterxml.jackson.annotation.JsonProperty("id")
    private Long searchLogId;

    @Column(name = "user_id")
    private Long userId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", insertable = false, updatable = false)
    @com.fasterxml.jackson.annotation.JsonIgnore
    private User user;

    @Column(name = "query_text", nullable = false)
    private String queryText;

    @Column(name = "timestamp", nullable = false)
    private Instant timestamp;

    @Column(name = "result_count")
    private int resultCount;

    @Column(name = "client_ip")
    private String clientIp;
}
