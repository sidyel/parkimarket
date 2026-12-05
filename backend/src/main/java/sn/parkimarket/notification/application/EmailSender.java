package sn.parkimarket.notification.application;

public interface EmailSender {

    void send(String to, String subject, String body);
}
