<#macro page title subtitle image="Loginimg.png" eyebrow="WelHire IAM" visualTitle="Secure access to your WelHire workspace." visualText="Your identity is protected throughout every step.">
    <div class="page-shell iam-shell login-page flow-page">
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
            <section class="login-card flow-card" aria-labelledby="flow-heading">
                <div class="image-section login-visual flow-visual" aria-hidden="true">
                    <div class="visual-copy">
                        <span class="visual-badge">AI-powered hiring</span>
                        <h2>${visualTitle}</h2>
                        <p>${visualText}</p>
                    </div>
                    <img src="${url.resourcesPath}/img/${image}" alt="" class="ai-illustration">
                </div>

                <div class="form-section flow-form-section">
                    <div class="form-container">
                        <div class="form-header">
                            <span class="form-eyebrow">${eyebrow}</span>
                            <h1 class="form-title" id="flow-heading">${title}</h1>
                            <p class="form-subtitle">${subtitle}</p>
                        </div>
                        <#nested>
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
</#macro>
