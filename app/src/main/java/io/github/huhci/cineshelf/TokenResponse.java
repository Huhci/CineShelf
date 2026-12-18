package io.github.huhci.cineshelf;

/** OAuth token payload returned by Trakt. */
public final class TokenResponse {
    public String accessToken = "";
    public String refreshToken = "";
    public String tokenType = "bearer";
    public String scope = "";
    public long expiresIn;
    public long createdAt;
}
