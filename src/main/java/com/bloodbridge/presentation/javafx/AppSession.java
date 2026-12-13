package com.bloodbridge.presentation.javafx;

import com.bloodbridge.common.exception.ValidationException;

/**
 * Holds lightweight demonstration operator session details for the desktop UI.
 * Note: Stage 5 does not implement production authentication or access control.
 */
public final class AppSession {

    private final String operatorName;
    private final String roleLabel;

    public AppSession(String operatorName, String roleLabel) {
        if (operatorName == null || operatorName.isBlank()) {
            throw new ValidationException("Operator name is required.");
        }
        if (roleLabel == null || roleLabel.isBlank()) {
            throw new ValidationException("Role selection is required.");
        }
        this.operatorName = operatorName.trim();
        this.roleLabel = roleLabel.trim();
    }

    public String getOperatorName() {
        return operatorName;
    }

    public String getRoleLabel() {
        return roleLabel;
    }
}
