package com.payora.backend.user;

import java.time.Instant;

import jakarta.persistence.*;

@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, columnDefinition = "varchar(20) default 'USER'")
    private Role role = Role.USER;

    @Column
    private String fullname;

    @Column(nullable = false, unique = true)
    private String username;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(nullable = false)
    private String password;

    @Column(nullable = true)
    private String avatar;

    @Column(name = "created_at", nullable = true)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = true)
    private Instant updatedAt;

    public User() {
    }

    public User(String fn, String un, String em, String ps) {
        this.fullname = fn;
        this.username = un;
        this.email = em;
        this.password = ps;
        this.role = Role.USER;
    }

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
        updatedAt = Instant.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }

    public Integer getId() {
        return this.id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public Role getRole() {
        return role;
    }

    public void setRole(Role role) {
        this.role = role;
    }

    public String getFullname() {
        return this.fullname;
    }

    public void setFullname(String fn) {
        this.fullname = fn;
    }

    public String getUsername() {
        return this.username;
    }

    public void setUsername(String un) {
        this.username = un;
    }

    public String getEmail() {
        return this.email;
    }

    public void setEmail(String em) {
        this.email = em;
    }

    public String getPassword() {
        return this.password;
    }

    public void setPassword(String ps) {
        this.password = ps;
    }

    public String getAvatar() {
        return this.avatar;
    }

    public void setAvatar(String av) {
        this.avatar = av;
    }

    public Instant getCreatedAt() {
        return this.createdAt;
    }

    public Instant getUpdatedAt() {
        return this.updatedAt;
    }
}
