# Image upload AWS settings

The API signs browser `PUT` uploads to `it-goes/images/uploads/*`, verifies them with
`HeadObject`, and deletes abandoned uploads after seven days. The bucket and region
come from `images.bucket` / `images.region` (defaults `it-goes` / `us-east-2`; see
`docs/configuration.md`). Credentials come from the standard SDK provider chain.

The browser sends `Content-Type` and `Cache-Control` with its signed `PUT` request.
The bucket CORS rule must allow `PUT` from the frontend origin and both headers.
The current rule allows `http://localhost:3000` with all request headers. Add the
production frontend origin when it is known.

The API identity has only these S3 permissions, limited to the upload prefix:

```json
{
  "Version": "2012-10-17",
  "Statement": [{
    "Effect": "Allow",
    "Action": ["s3:PutObject", "s3:GetObject", "s3:DeleteObject"],
    "Resource": "arn:aws:s3:::it-goes/images/uploads/*"
  }]
}
```

It cannot list the bucket, touch objects outside `images/uploads/`, or change IAM, so
bucket configuration (CORS, policy) needs an administrator. Visitors read images only
through CloudFront (Origin Access Control); S3 Block Public Access stays enabled.
