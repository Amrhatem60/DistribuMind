package com.distribumind.shared.integration;

import java.util.Arrays;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

public final class WarehouseFixture {
    private WarehouseFixture() {}
    public static UUID account(JdbcTemplate jdbc,String email,String... roles) {
        UUID id=jdbc.queryForObject("""
                INSERT INTO users(full_name,email,password_hash) VALUES ('Fixture',?,'unused') RETURNING id
                """,UUID.class,email);
        grant(jdbc,id,roles);
        return id;
    }
    public static void grant(JdbcTemplate jdbc,UUID id,String... roles) {
        for(String role:roles) jdbc.update("INSERT INTO user_roles SELECT ?,id FROM roles WHERE name=? ON CONFLICT DO NOTHING",id,role);
    }
    public static void login(String email,String... roles) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(email,null,
                Arrays.stream(roles).map(r->new SimpleGrantedAuthority("ROLE_"+r)).toList()));
    }
    public static void term(JdbcTemplate jdbc,UUID site,UUID user,boolean primary) {
        jdbc.update("""
                INSERT INTO warehouse_assignments(warehouse_id,user_id,kind,assigned_by,assignment_reason)
                VALUES (?,?,?,?,'Integration fixture')
                """,site,user,primary ? "PRIMARY_MANAGER" : "MEMBER",user);
        if(primary) jdbc.update("UPDATE warehouses SET operational_active=true WHERE id=?",site);
    }
}
