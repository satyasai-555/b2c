<#import "template.ftl" as layout>
<#import "welhire-layout.ftl" as welhire>
<@layout.registrationLayout displayInfo=false displayMessage=false; section>
    <#if section = "header">
        <span class="sr-only">Update password</span>
    <#elseif section = "form">
        <@welhire.page
            title="Create a new password"
            subtitle="Choose a strong password you haven’t used for this account before."
            image="update-password.jpg"
            eyebrow="Account security"
            visualTitle="A stronger password keeps your account safer."
            visualText="Use a unique combination of letters, numbers, and symbols.">
            <form action="${url.loginAction}" method="post" class="login-form">
                <#if messagesPerField.existsError('password-new')>
                    <div class="error-msg" role="alert" aria-live="polite">${kcSanitize(messagesPerField.get('password-new'))?no_esc}</div>
                <#elseif messagesPerField.existsError('password-confirm')>
                    <div class="error-msg" role="alert" aria-live="polite">${kcSanitize(messagesPerField.get('password-confirm'))?no_esc}</div>
                <#elseif message?has_content>
                    <div class="error-msg" role="alert" aria-live="polite">${kcSanitize(message.summary)?no_esc}</div>
                </#if>
                <div class="input-group">
                    <label class="input-label" for="password-new">${msg("passwordNew")}</label>
                    <div class="input-wrapper">
                        <span class="input-icon" aria-hidden="true">
                            <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><rect x="3" y="11" width="18" height="10" rx="2"></rect><path d="M7 11V7a5 5 0 0 1 10 0v4"></path></svg>
                        </span>
                        <input type="password" class="input-field password-field" id="password-new"
                            name="password-new" autocomplete="new-password" placeholder="Enter a new password"
                            aria-describedby="password-requirements"
                            aria-invalid="<#if messagesPerField.existsError('password-new')>true<#else>false</#if>" autofocus required>
                        <button type="button" class="password-toggle" aria-label="${msg("showPassword")}"
                            aria-controls="password-new" data-toggle-target="password-new">
                            <svg aria-hidden="true" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M1 12s4-8 11-8 11 8 11 8-4 8-11 8-11-8-11-8z"></path><circle cx="12" cy="12" r="3"></circle></svg>
                        </button>
                    </div>
                </div>
                <div class="password-requirements" id="password-requirements">
                    <p>Your password must include:</p>
                    <ul>
                        <#if passwordPolicies??>
                            <#if passwordPolicies.length??><li>At least ${passwordPolicies.length} characters</li></#if>
                            <#if passwordPolicies.upperCase??><li>At least ${passwordPolicies.upperCase} uppercase letter</li></#if>
                            <#if passwordPolicies.lowerCase??><li>At least ${passwordPolicies.lowerCase} lowercase letter</li></#if>
                            <#if passwordPolicies.digits??><li>At least ${passwordPolicies.digits} number</li></#if>
                            <#if passwordPolicies.specialChars??><li>At least ${passwordPolicies.specialChars} special character</li></#if>
                            <#if passwordPolicies.notUsername?? && passwordPolicies.notUsername><li>Must not contain your username</li></#if>
                            <#if passwordPolicies.notEmail?? && passwordPolicies.notEmail><li>Must not be your email address</li></#if>
                        <#else>
                            <li>At least 12 characters</li>
                            <li>At least 1 uppercase letter</li>
                            <li>At least 1 number</li>
                            <li>At least 1 special character</li>
                        </#if>
                    </ul>
                </div>
                <div class="input-group">
                    <label class="input-label" for="password-confirm">${msg("passwordConfirm")}</label>
                    <div class="input-wrapper">
                        <span class="input-icon" aria-hidden="true">
                            <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><rect x="3" y="11" width="18" height="10" rx="2"></rect><path d="M7 11V7a5 5 0 0 1 10 0v4"></path></svg>
                        </span>
                        <input type="password" class="input-field password-field" id="password-confirm"
                            name="password-confirm" autocomplete="new-password" placeholder="Confirm the new password"
                            aria-invalid="<#if messagesPerField.existsError('password-confirm')>true<#else>false</#if>" required>
                        <button type="button" class="password-toggle" aria-label="${msg("showPassword")}"
                            aria-controls="password-confirm" data-toggle-target="password-confirm">
                            <svg aria-hidden="true" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M1 12s4-8 11-8 11 8 11 8-4 8-11 8-11-8-11-8z"></path><circle cx="12" cy="12" r="3"></circle></svg>
                        </button>
                    </div>
                </div>
                <label class="remember-row" for="logout-sessions">
                    <input type="checkbox" id="logout-sessions" name="logout-sessions" value="on" checked>
                    <span>Sign out of other devices</span>
                </label>
                <button type="submit" class="login-button"><span>${msg("doSubmit")!"Update password"}</span></button>
                <div class="watermark"><span class="status-dot" aria-hidden="true"></span>Protected by WelHire IAM</div>
            </form>
            <script src="${url.resourcesPath}/js/forms.js"></script>
        </@welhire.page>
    </#if>
</@layout.registrationLayout>
