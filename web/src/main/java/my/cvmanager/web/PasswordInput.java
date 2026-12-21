package my.cvmanager.web;

import jakarta.enterprise.context.RequestScoped;

/**
 * Holds raw password form values only for the current HTTP request.
 */
@RequestScoped
public class PasswordInput {
    private String password;
    private String confirmPassword;

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getConfirmPassword() {
        return confirmPassword;
    }

    public void setConfirmPassword(String confirmPassword) {
        this.confirmPassword = confirmPassword;
    }

    public void clear() {
        password = null;
        confirmPassword = null;
    }
}
