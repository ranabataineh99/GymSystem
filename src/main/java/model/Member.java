package model;

public class Member {
    private final String name;
    private final int age;
    private final String email;
    private final String phone;

    public Member(String name, int age) {
        this(name, age, null, null);
    }

    public Member(String name, int age, String email, String phone) {
        this.name = name;
        this.age = age;
        this.email = email;
        this.phone = phone;
    }

    public String getName() {
        return name;
    }

    public int getAge() {
        return age;
    }

    public String getEmail() {
        return email;
    }

    public String getPhone() {
        return phone;
    }
}