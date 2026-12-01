import { DefaultAzureCredential } from "@azure/identity";
import { BlobServiceClient, BlobSASPermissions, SASProtocol, generateBlobSASQueryParameters } from "@azure/storage-blob";
export type UploadGrant = { uploadUrl: string; blobName: string; expiry: string; contentType: string };
export class InterviewStorage {
  private readonly container = process.env.AZURE_STORAGE_CONTAINER;
  private readonly account = process.env.AZURE_STORAGE_ACCOUNT;
  private readonly endpoint = process.env.AZURE_STORAGE_BLOB_ENDPOINT;
  async createGrant(candidateId: string, interviewId: string, contentType: string): Promise<UploadGrant> {
    if (!this.container || !this.account || !this.endpoint) throw new Error("Azure Blob Storage is not configured");
    const extension = contentType.includes("mp4") ? "mp4" : "webm";
    const blobName = `candidates/${candidateId}/interviews/${interviewId}/interview.${extension}`;
    const expiry = new Date(Date.now() + 15 * 60_000).toISOString();
    const client = new BlobServiceClient(this.endpoint, new DefaultAzureCredential());
    const delegationKey = await client.getUserDelegationKey(new Date(), new Date(Date.now() + 15 * 60_000));
    const sas = generateBlobSASQueryParameters({ containerName: this.container, blobName, permissions: BlobSASPermissions.parse("cw"), startsOn: new Date(Date.now() - 60_000), expiresOn: new Date(expiry), protocol: SASProtocol.Https }, delegationKey, this.account).toString();
    return { uploadUrl: `${this.endpoint}/${this.container}/${blobName}?${sas}`, blobName, expiry, contentType };
  }
  async verifyExists(blobName: string) { if (!this.container || !this.endpoint) throw new Error("Azure Blob Storage is not configured"); return new BlobServiceClient(this.endpoint, new DefaultAzureCredential()).getContainerClient(this.container).getBlobClient(blobName).exists(); }
}
