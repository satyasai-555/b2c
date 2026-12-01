<#import "template.ftl" as layout>
<#import "passkeys.ftl" as passkeys>
<@layout.registrationLayout displayMessage=false displayInfo=realm.password && realm.registrationAllowed && !registrationDisabled??; section>
    <#if section = "header">
        <span class="sr-only">${realm.displayName!realm.name}</span>
    <#elseif section = "form">
        <div class="page-shell iam-shell login-page">
            <div class="login-orb login-orb-one" aria-hidden="true"></div>
            <div class="login-orb login-orb-two" aria-hidden="true"></div>

            <header class="header login-header">
                <div class="header-container">
                    <a class="logo-container" href="${url.loginUrl}" aria-label="WelHire home">
                        <img src="${url.resourcesPath}/img/welhirelogo.png" alt="WelHire">
                    </a>
                </div>
            </header>

            <main class="main-content">
                <section class="login-card" aria-labelledby="login-heading">
                    <div class="image-section login-visual" aria-hidden="true">
                        <div class="visual-copy">
                            <span class="visual-badge">AI-powered hiring</span>
                            <h2>Great opportunities start with one secure login.</h2>
                            <p>Your WelHire workspace brings candidates, interviews, and insights together.</p>
                        </div>
                        <img src="${url.resourcesPath}/img/Loginimg.png" alt="" class="ai-illustration">
                    </div>

                    <div class="form-section">
                        <div class="form-container">
                            <div class="form-header">
                                <span class="form-eyebrow">Welcome back</span>
                                <h1 class="form-title" id="login-heading">Sign in to WelHire</h1>
                                <p class="form-subtitle"><#if realm.password>Enter your registered email and password to continue.<#else>Choose a sign-in provider to continue.</#if></p>
                            </div>

                            <#if message?has_content>
                                <div class="error-msg" role="alert" aria-live="polite">
                                    ${kcSanitize(message.summary)?no_esc}
                                </div>
                            </#if>

                            <#if realm.password>
                            <form class="login-form" method="post" action="${url.loginAction}">
                                <#if !usernameHidden??>
                                <div class="input-group">
                                    <label class="input-label" for="username">Email address</label>
                                    <div class="input-wrapper">
                                        <span class="input-icon">
                                            <svg aria-hidden="true" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
                                                <path d="M20 21v-2a4 4 0 0 0-4-4H8a4 4 0 0 0-4 4v2"></path>
                                                <circle cx="12" cy="7" r="4"></circle>
                                            </svg>
                                        </span>
                                        <input
                                            type="text"
                                            class="input-field"
                                            placeholder="you@company.com"
                                            name="username"
                                            id="username"
                                            value="${(login.username!'')}"
                                            autocomplete="${(enableWebAuthnConditionalUI?has_content)?then('username webauthn', 'username')}"
                                            autofocus
                                            aria-invalid="<#if messagesPerField.existsError('username','password')>true<#else>false</#if>"
                                            dir="ltr"
                                            required
                                        />
                                    </div>
                                </div>
                                </#if>

                                <div class="input-group">
                                    <div class="label-row">
                                        <label class="input-label" for="password">Password</label>
                                        <#if realm.resetPasswordAllowed>
                                            <a href="${url.loginResetCredentialsUrl}" class="forgot-link">Forgot password?</a>
                                        </#if>
                                    </div>
                                    <div class="input-wrapper">
                                        <span class="input-icon">
                                            <svg aria-hidden="true" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
                                                <rect x="3" y="11" width="18" height="11" rx="2" ry="2"></rect>
                                                <path d="M7 11V7a5 5 0 0 1 10 0v4"></path>
                                            </svg>
                                        </span>
                                        <input
                                            type="password"
                                            class="input-field password-field"
                                            placeholder="Enter your password"
                                            name="password"
                                            id="password"
                                            autocomplete="current-password"
                                            aria-invalid="<#if messagesPerField.existsError('username','password')>true<#else>false</#if>"
                                            required
                                        />
                                        <button
                                            type="button"
                                            class="password-toggle"
                                            aria-label="${msg("showPassword")}"
                                            aria-controls="password"
                                            data-toggle-target="password">
                                            <svg aria-hidden="true" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
                                                <path d="M1 12s4-8 11-8 11 8 11 8-4 8-11 8-11-8-11-8z"></path>
                                                <circle cx="12" cy="12" r="3"></circle>
                                            </svg>
                                        </button>
                                    </div>
                                </div>

                                <input type="hidden" id="id-hidden-input" name="credentialId" <#if auth.selectedCredential?has_content>value="${auth.selectedCredential}"</#if>/>
                                <#if realm.rememberMe && !usernameHidden??>
                                    <label class="remember-row" for="rememberMe">
                                        <input id="rememberMe" name="rememberMe" type="checkbox" <#if login.rememberMe??>checked</#if> />
                                        <span>Keep me signed in</span>
                                    </label>
                                </#if>

                                <button type="submit" class="login-button" name="login" id="kc-login">
                                    <span>Sign in securely</span>
                                    <svg aria-hidden="true" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
                                        <path d="M5 12h14"></path>
                                        <path d="m13 6 6 6-6 6"></path>
                                    </svg>
                                </button>
                            </form>
                            </#if>

                            <#if social?? && social.providers?has_content>
                                <div class="provider-section" id="kc-social-providers">
                                    <#if realm.password>
                                        <div class="provider-divider"><span>Or continue with</span></div>
                                    </#if>
                                    <ul class="provider-list">
                                        <#list social.providers as provider>
                                            <li>
                                                <a class="provider-link" href="${provider.loginUrl}" id="social-${provider.alias}">
                                                    <span>${kcSanitize(provider.displayName!provider.alias)?no_esc}</span>
                                                    <svg aria-hidden="true" width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M5 12h14"></path><path d="m13 6 6 6-6 6"></path></svg>
                                                </a>
                                            </li>
                                        </#list>
                                    </ul>
                                </div>
                            </#if>

                            <div class="watermark">
                                <span class="status-dot" aria-hidden="true"></span>
                                Protected by WelHire IAM
                            </div>

                            <@passkeys.conditionalUIData />
                        </div>
                    </div>
                </section>
            </main>

            <footer class="footer">
                <div class="footer-container">
                    <p>&copy; Copyright By Welspun Transformation Services Limited</p>
                    <p>Privacy Policy | Terms &amp; Conditions</p>
                </div>
            </footer>
        </div>
        <script src="${url.resourcesPath}/js/forms.js"></script>
    </#if>
</@layout.registrationLayout>
