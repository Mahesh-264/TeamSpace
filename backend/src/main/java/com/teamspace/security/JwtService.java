package com.teamspace.security;
import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.*;
@Service
public class JwtService {
 private final SecretKey key; private final long expiry;
 public JwtService(@Value("${teamspace.jwt.secret}")String secret,@Value("${teamspace.jwt.expiration-ms}")long expiry){
  if(secret.getBytes(StandardCharsets.UTF_8).length<32)throw new IllegalStateException("JWT secret must be at least 32 bytes");
  key=Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));this.expiry=expiry;
 }
 public String generate(UUID id){Date now=new Date();return Jwts.builder().subject(id.toString()).issuedAt(now).expiration(new Date(now.getTime()+expiry)).signWith(key).compact();}
 public UUID userId(String token){return UUID.fromString(Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload().getSubject());}
}
