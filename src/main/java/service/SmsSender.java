package service;

public interface SmsSender {
    boolean isConfigured();

    /** Returns normally only if the provider accepted the message. */
    void send(String phone, String text) throws Exception;
}
