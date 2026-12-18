package io.github.huhci.cineshelf;

/** Device authorization payload returned by Trakt. */
public final class DeviceCode {
    public String deviceCode = "";
    public String userCode = "";
    public String verificationUrl = "https://auth.trakt.tv/activate";
    public int expiresIn = 600;
    public int interval = 5;
}
