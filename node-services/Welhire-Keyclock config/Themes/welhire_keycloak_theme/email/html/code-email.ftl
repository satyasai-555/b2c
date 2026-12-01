<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>WelHire verification code</title>
</head>
<body style="margin:0;padding:0;background-color:#f5f5f5;font-family:Arial,Helvetica,sans-serif;color:#111827;">
  <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" style="background-color:#f5f5f5;">
    <tr>
      <td align="center" style="padding:24px 12px;">
        <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0"
          style="max-width:600px;background-color:#ffffff;border:1px solid #e5e7eb;border-radius:12px;overflow:hidden;">
          <tr>
            <td align="center" style="padding:12px 24px;border-bottom:1px solid #e5e7eb;font-size:22px;line-height:28px;font-weight:700;color:#25256f;">
              <img src="https://wgschittibot2.blob.core.windows.net/uploads/images/welhire-logo.png"
                alt="WelHire Logo" width="100" style="display:block;max-width:100%;height:auto;" />
            </td>
          </tr>

          <tr>
            <td style="padding:36px 36px 32px;">
              <#assign firstName = (user.firstName)!''>
              <#assign lastName = (user.lastName)!''>
              <#assign fullName = (firstName + ' ' + lastName)?trim>
              <p style="margin:0 0 24px;font-size:18px;line-height:28px;font-weight:700;color:#111827;">
                Hi <#if fullName?has_content>${fullName}<#else>${(username!'Candidate')}</#if>,
              </p>

              <p style="margin:0 0 34px;font-size:18px;line-height:28px;font-weight:600;color:#111827;">
                Use the code below to verify your identity and access your WelHire AI interview.
              </p>

              <p style="margin:0 0 32px;text-align:center;font-size:36px;line-height:44px;font-weight:500;letter-spacing:12px;color:#25256f;">
                ${code}
              </p>

              <#if ttl??>
                <#assign expiryMinutes = (ttl / 60)?round>
                <p style="margin:0;text-align:center;font-size:16px;line-height:24px;font-weight:600;color:#374151;">
                  This code is valid for ${expiryMinutes} minutes and can be used once.
                </p>
              </#if>
            </td>
          </tr>

          <tr>
            <td style="padding:26px 36px;border-top:1px solid #e5e7eb;">
              <p style="margin:0 0 16px;font-size:15px;line-height:23px;color:#374151;">
                Didn't request this? You can safely ignore this email &mdash; no action is needed.
              </p>
              <p style="margin:0;font-size:14px;line-height:22px;color:#6b7280;">
                This is an automated message from WelHire. Please do not reply.
              </p>
            </td>
          </tr>
        </table>
      </td>
    </tr>
  </table>
</body>
</html>
