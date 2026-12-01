<#import "template.ftl" as layout>
<#import "welhire-layout.ftl" as welhire>
<@layout.registrationLayout displayMessage=false displayInfo=false; section>
    <#if section = "header">
        <span class="sr-only">Email verification</span>
    <#elseif section = "form">
        <@welhire.page
            title="Verify your email"
            subtitle="Enter the six-digit verification code sent to your registered email."
            image="otpimg.png"
            eyebrow="Security check"
            visualTitle="One quick check to keep your account safe."
            visualText="Verification codes help ensure that only you can continue.">
            <form action="${url.loginAction}" method="post" class="login-form">
                <#if messagesPerField.existsError('emailCode')>
                    <div class="error-msg" role="alert" aria-live="polite">${kcSanitize(messagesPerField.get('emailCode'))?no_esc}</div>
                <#elseif message?has_content>
                    <#if message.type == 'success' || message.type == 'info'>
                        <div class="success-msg" role="status" aria-live="polite">${kcSanitize(message.summary)?no_esc}</div>
                    <#else>
                        <div class="error-msg" role="alert" aria-live="assertive">${kcSanitize(message.summary)?no_esc}</div>
                    </#if>
                </#if>
                <div class="input-group">
                    <label class="input-label" for="emailCode">Verification code</label>
                    <div class="input-wrapper">
                        <input id="emailCode" name="emailCode" placeholder="000000" autocomplete="one-time-code"
                            type="password" class="input-field password-field otp-input" inputmode="numeric"
                            maxlength="6" pattern="[0-9]*"
                            aria-invalid="<#if messagesPerField.existsError('emailCode')>true<#else>false</#if>" autofocus required>
                        <button type="button" class="password-toggle" aria-label="${msg("showPassword")}"
                            aria-controls="emailCode" data-toggle-target="emailCode">
                            <svg aria-hidden="true" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M1 12s4-8 11-8 11 8 11 8-4 8-11 8-11-8-11-8z"></path><circle cx="12" cy="12" r="3"></circle></svg>
                        </button>
                    </div>
                    <p class="helper-text">The code is valid for five minutes.</p>
                </div>
                <button type="submit" class="login-button" name="login" id="kc-login"><span>Verify and continue</span></button>
                <div class="flow-secondary-actions">
                    <button type="submit" name="resend" value="true" formnovalidate class="flow-text-button">Resend code</button>
                    <button type="submit" name="cancel" value="true" formnovalidate class="flow-text-button flow-cancel-button">Cancel</button>
                </div>
                <div class="watermark"><span class="status-dot" aria-hidden="true"></span>Protected by WelHire IAM</div>
            </form>
            <script src="${url.resourcesPath}/js/forms.js"></script>
        </@welhire.page>
    </#if>
</@layout.registrationLayout>
