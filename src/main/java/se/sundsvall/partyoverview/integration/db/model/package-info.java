/**
 * The entities, embeddables and enums of party-overview's tables.
 * <p>
 * Mapping conventions that {@code schema.sql}, generated from the entities, and the Flyway migration share:
 * <ul>
 * <li>An enum is mapped with {@code @Enumerated(STRING)} and {@code columnDefinition = "varchar(n)"}, so that the
 * column is a plain {@code varchar} without a check and a new value needs no migration. With a length alone, Hibernate
 * would generate a native {@code enum} type or a check constraint.</li>
 * <li>Timestamps are {@code datetime(6)} with {@code @TimeZoneStorage(NORMALIZE)}, which normalizes them to UTC, the
 * zone in {@code hibernate.jdbc.time_zone}. {@code created} is set in {@code @PrePersist} and {@code modified} in
 * {@code @PreUpdate}, both truncated to milliseconds.</li>
 * <li>A row under a customer or a label refers to its parent with a lazy {@code @ManyToOne}, or a {@code @OneToOne}
 * with {@code @MapsId}, and {@code @OnDelete(action = CASCADE)}, and the parent has no collection, so the database's
 * cascades delete the children. The parent in the SNI tree has no cascade, so a code with children cannot be deleted.
 * {@code equals}, {@code hashCode} and {@code toString} use the parent's id and leave out the entity's own
 * {@code @ElementCollection}, so they never load anything lazy.</li>
 * </ul>
 */
package se.sundsvall.partyoverview.integration.db.model;
