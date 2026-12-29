import KottageClient from '../kottageClient'

const createEntry = async (title: string, body: string) => {
  return KottageClient.entriesPost({
    entriesPostRequest: {
      title,
      body,
    },
  })
}

const getEntries = async (limit: number = 20, offset: number = 0) => {
  return KottageClient.entriesGet({
    limit,
    offset,
  })
}

const fetchEntry = async (serialNumber: number) => {
  return KottageClient.entriesSerialNumberGet({ serialNumber })
}

const deleteEntry = async (serialNumber: number) => {
  return KottageClient.entriesSerialNumberDelete({ serialNumber })
}

const createComment = async (
  serialNumber: number,
  name: string,
  body: string,
) => {
  return KottageClient.entriesSerialNumberCommentsPost({
    serialNumber,
    commentsPostRequest: {
      name,
      body,
    },
  })
}

const fetchComments = async (serialNumber: number, limit?: number) => {
  return KottageClient.entriesSerialNumberCommentsGet({ serialNumber, limit })
}

const setCommentHidden = async (
  serialNumber: number,
  commentId: number,
  hidden: boolean,
) => {
  return KottageClient.entriesSerialNumberCommentsCommentIdPatch({
    serialNumber,
    commentId,
    commentPatchRequest: { hidden },
  })
}

const EntryRepository = {
  createEntry,
  getEntries,
  fetchEntry,
  deleteEntry,
  createComment,
  fetchComments,
  setCommentHidden,
}

export default EntryRepository
